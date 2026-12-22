package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.GradeView;
import com.jxust.grade.dto.MyGradesView;
import com.jxust.grade.dto.ScoreInput;
import com.jxust.grade.entity.Course;
import com.jxust.grade.entity.Enrollment;
import com.jxust.grade.entity.Grade;
import com.jxust.grade.entity.GradeChangeLog;
import com.jxust.grade.entity.Student;
import com.jxust.grade.entity.SysUser;
import com.jxust.grade.entity.Teacher;
import com.jxust.grade.entity.TeachingClass;
import com.jxust.grade.mapper.CourseMapper;
import com.jxust.grade.mapper.EnrollmentMapper;
import com.jxust.grade.mapper.GradeChangeLogMapper;
import com.jxust.grade.mapper.GradeMapper;
import com.jxust.grade.mapper.StudentMapper;
import com.jxust.grade.mapper.SysUserMapper;
import com.jxust.grade.mapper.TeacherMapper;
import com.jxust.grade.mapper.TeachingClassMapper;
import com.jxust.grade.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 成绩全流程：录入草稿→提交→教务审核发布→改分留痕→补考。数据隔离在服务层强制（与 @PreAuthorize 双保险）。 */
@Service
public class GradeService {

    private static final String DRAFT = "DRAFT";
    private static final String SUBMITTED = "SUBMITTED";
    private static final String PUBLISHED = "PUBLISHED";
    private static final BigDecimal SIXTY = new BigDecimal("60");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final GradeMapper gradeMapper;
    private final GradeChangeLogMapper gradeChangeLogMapper;
    private final EnrollmentMapper enrollmentMapper;
    private final TeachingClassMapper teachingClassMapper;
    private final TeacherMapper teacherMapper;
    private final CourseMapper courseMapper;
    private final StudentMapper studentMapper;
    private final SysUserMapper sysUserMapper;
    private final StatsService statsService;

    public GradeService(GradeMapper gradeMapper, GradeChangeLogMapper gradeChangeLogMapper,
                        EnrollmentMapper enrollmentMapper, TeachingClassMapper teachingClassMapper,
                        TeacherMapper teacherMapper, CourseMapper courseMapper, StudentMapper studentMapper,
                        SysUserMapper sysUserMapper, StatsService statsService) {
        this.gradeMapper = gradeMapper;
        this.gradeChangeLogMapper = gradeChangeLogMapper;
        this.enrollmentMapper = enrollmentMapper;
        this.teachingClassMapper = teachingClassMapper;
        this.teacherMapper = teacherMapper;
        this.courseMapper = courseMapper;
        this.studentMapper = studentMapper;
        this.sysUserMapper = sysUserMapper;
        this.statsService = statsService;
    }

    /** 教师录入草稿：仅本人教学班 + 仅 DRAFT；权重0项归一为 null；未录全时 total/point 为 null。 */
    @Transactional
    public Grade saveDraft(Long teacherUserId, Long gradeId, ScoreInput input) {
        GradeContext ctx = loadContextForUpdate(gradeId);
        requireTeacherOwns(teacherUserId, ctx.teachingClass());
        Grade grade = ctx.grade();
        if (!DRAFT.equals(grade.getStatus())) {
            throw new BizException("仅草稿状态可录入成绩");
        }
        validateScores(input);
        ScoreInput normalized = normalize(input, ctx.course());
        grade.setUsualScore(normalized.usualScore());
        grade.setExperimentScore(normalized.experimentScore());
        grade.setFinalScore(normalized.finalScore());
        BigDecimal total = GradeCalc.totalOf(normalized, ctx.course());
        grade.setTotalScore(total);
        grade.setGradePoint(GradeCalc.pointOf(total));
        gradeMapper.updateById(grade);
        return grade;
    }

    /** 教师提交：权重>0 项必须齐全且在 0..100；DRAFT→SUBMITTED，清空上次驳回理由。 */
    @Transactional
    public Grade submit(Long teacherUserId, Long gradeId) {
        GradeContext ctx = loadContextForUpdate(gradeId);
        requireTeacherOwns(teacherUserId, ctx.teachingClass());
        Grade grade = ctx.grade();
        if (!DRAFT.equals(grade.getStatus())) {
            throw new BizException("仅草稿状态可提交");
        }
        ScoreInput input = new ScoreInput(grade.getUsualScore(), grade.getExperimentScore(), grade.getFinalScore());
        validateScores(input);
        requireComplete(input, ctx.course(), "成绩未录全，无法提交");
        BigDecimal total = GradeCalc.totalOf(input, ctx.course());
        grade.setTotalScore(total);
        grade.setGradePoint(GradeCalc.pointOf(total));
        grade.setStatus(SUBMITTED);
        grade.setSubmittedAt(LocalDateTime.now());
        grade.setRejectReason(null);
        gradeMapper.updateById(grade);
        return grade;
    }

    /** 教务审核：仅 ADMIN + 仅 SUBMITTED；通过→PUBLISHED，驳回→DRAFT+必填理由。 */
    @Transactional
    public Grade review(Long adminUserId, Long gradeId, boolean approved, String rejectReason) {
        requireAdmin(adminUserId);
        Grade grade = requireGradeForUpdate(gradeId);
        if (!SUBMITTED.equals(grade.getStatus())) {
            throw new BizException("仅已提交状态可审核");
        }
        if (approved) {
            grade.setStatus(PUBLISHED);
            grade.setPublishedAt(LocalDateTime.now());
            grade.setRejectReason(null);
        } else {
            if (rejectReason == null || rejectReason.isBlank()) {
                throw new BizException("驳回必须填写理由");
            }
            grade.setStatus(DRAFT);
            grade.setRejectReason(rejectReason);
            grade.setSubmittedAt(null);
        }
        gradeMapper.updateById(grade);
        return grade;
    }

    /** 教务改分：仅 ADMIN + 仅 PUBLISHED + 必填理由；重算 total/point，逐字段（仅变化项）写 grade_change_log。 */
    @Transactional
    public Grade changePublished(Long adminUserId, Long gradeId, ScoreInput input, String reason) {
        requireAdmin(adminUserId);
        GradeContext ctx = loadContextForUpdate(gradeId);
        Grade grade = ctx.grade();
        if (!PUBLISHED.equals(grade.getStatus())) {
            throw new BizException("仅已发布成绩可改分");
        }
        if (reason == null || reason.isBlank()) {
            throw new BizException("改分必须填写理由");
        }
        validateScores(input);
        ScoreInput normalized = normalize(input, ctx.course());
        requireComplete(normalized, ctx.course(), "成绩未录全，无法改分");
        BigDecimal newTotal = GradeCalc.totalOf(normalized, ctx.course());
        BigDecimal newPoint = GradeCalc.pointOf(newTotal);
        logChange(grade.getId(), adminUserId, "usual_score", grade.getUsualScore(), normalized.usualScore(), reason);
        logChange(grade.getId(), adminUserId, "experiment_score", grade.getExperimentScore(), normalized.experimentScore(), reason);
        logChange(grade.getId(), adminUserId, "final_score", grade.getFinalScore(), normalized.finalScore(), reason);
        logChange(grade.getId(), adminUserId, "total_score", grade.getTotalScore(), newTotal, reason);
        logChange(grade.getId(), adminUserId, "grade_point", grade.getGradePoint(), newPoint, reason);
        grade.setUsualScore(normalized.usualScore());
        grade.setExperimentScore(normalized.experimentScore());
        grade.setFinalScore(normalized.finalScore());
        grade.setTotalScore(newTotal);
        grade.setGradePoint(newPoint);
        // final-fix F8：新总评达到及格后清空陈旧补考字段，避免导出/GPA 仍按补考口径展示
        if (newTotal != null && newTotal.compareTo(SIXTY) >= 0) {
            grade.setMakeupScore(null);
            grade.setIsMakeupPassed(0);
        }
        gradeMapper.updateById(grade);
        return grade;
    }

    /** 教师录补考：仅本人班 + 仅 PUBLISHED + 总评<60 才有资格；不变式 makeup_score>=60 ⟺ is_makeup_passed=1 同时回填。 */
    @Transactional
    public Grade enterMakeup(Long teacherUserId, Long gradeId, BigDecimal makeupScore) {
        GradeContext ctx = loadContextForUpdate(gradeId);
        requireTeacherOwns(teacherUserId, ctx.teachingClass());
        Grade grade = ctx.grade();
        if (!PUBLISHED.equals(grade.getStatus())) {
            throw new BizException("仅已发布成绩可录入补考");
        }
        if (grade.getTotalScore() == null) {
            throw new BizException("成绩未录全，不具备补考资格");
        }
        if (grade.getTotalScore().compareTo(SIXTY) >= 0) {
            throw new BizException("总评成绩及格，不具备补考资格");
        }
        if (makeupScore == null) {
            throw new BizException("补考成绩不能为空");
        }
        if (makeupScore.compareTo(BigDecimal.ZERO) < 0 || makeupScore.compareTo(HUNDRED) > 0) {
            throw new BizException("成绩必须在0到100之间");
        }
        boolean passed = makeupScore.compareTo(SIXTY) >= 0;
        grade.setMakeupScore(makeupScore);
        grade.setIsMakeupPassed(passed ? 1 : 0);
        gradeMapper.updateById(grade);
        return grade;
    }

    /** 分页：ADMIN 全量；TEACHER 限本人教学班；STUDENT 限本人选课。成绩→选课→教学班链路过滤。 */
    public PageResult<GradeView> pageForUser(LoginUser user, Long teachingClassId, String status, int page, int size) {
        List<Long> enrollmentIds;
        if ("ADMIN".equals(user.role())) {
            if (teachingClassId != null) {
                enrollmentIds = enrollmentMapper.selectList(
                        new QueryWrapper<Enrollment>().eq("teaching_class_id", teachingClassId))
                        .stream().map(Enrollment::getId).toList();
            } else {
                enrollmentIds = null; // 管理员无过滤
            }
        } else if ("TEACHER".equals(user.role())) {
            Teacher teacher = requireTeacher(user.id());
            List<Long> ownClassIds = teachingClassMapper.selectList(
                    new QueryWrapper<TeachingClass>().eq("teacher_id", teacher.getId()))
                    .stream().map(TeachingClass::getId).toList();
            if (teachingClassId != null && !ownClassIds.contains(teachingClassId)) {
                throw new BizException(403, "无权查看他人教学班");
            }
            List<Long> classIds = teachingClassId != null ? List.of(teachingClassId) : ownClassIds;
            if (classIds.isEmpty()) {
                return PageResult.of(List.of(), 0, page, size);
            }
            enrollmentIds = enrollmentMapper.selectList(
                    new QueryWrapper<Enrollment>().in("teaching_class_id", classIds))
                    .stream().map(Enrollment::getId).toList();
        } else {
            Student student = studentMapper.selectOne(new QueryWrapper<Student>().eq("user_id", user.id()));
            if (student == null) {
                // final-fix F9：与 CurrentStudentResolver 同条件同码（400 业务错误，而非 403 越权）
                throw new BizException("当前账号未绑定学生档案");
            }
            enrollmentIds = enrollmentMapper.selectList(
                    new QueryWrapper<Enrollment>().eq("student_id", student.getId()))
                    .stream().map(Enrollment::getId).toList();
        }
        if (enrollmentIds != null && enrollmentIds.isEmpty()) {
            return PageResult.of(List.of(), 0, page, size);
        }
        boolean studentView = "STUDENT".equals(user.role());
        QueryWrapper<Grade> wrapper = new QueryWrapper<>();
        if (enrollmentIds != null) {
            wrapper.in("enrollment_id", enrollmentIds);
        }
        if (studentView) {
            // 修复轮 Important#1：学生仅可见 PUBLISHED，忽略请求传入的 status
            wrapper.eq("status", PUBLISHED);
        } else if (status != null && !status.isBlank()) {
            wrapper.eq("status", status);
        }
        wrapper.orderByDesc("id");
        Page<Grade> result = gradeMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(toViews(result.getRecords(), studentView), result.getTotal(), page, size);
    }

    /** 学生本人成绩：仅 PUBLISHED + GPA（同课重修取最高，补考过按60）+ 排名占位（Task10）。 */
    public MyGradesView myGrades(Long studentId) {
        List<Enrollment> enrollments = enrollmentMapper.selectList(
                new QueryWrapper<Enrollment>().eq("student_id", studentId));
        List<GradeView> views = List.of();
        BigDecimal gpa = new BigDecimal("0.00");
        if (!enrollments.isEmpty()) {
            List<Long> ids = enrollments.stream().map(Enrollment::getId).toList();
            List<Grade> published = gradeMapper.selectList(
                    new QueryWrapper<Grade>().in("enrollment_id", ids).eq("status", PUBLISHED).orderByDesc("id"));
            views = toViews(published, true); // 学生视图剔除内部驳回理由（修复轮 Important#1）
            List<GradeCalc.GpaItem> items = views.stream()
                    .map(v -> new GradeCalc.GpaItem(v.courseId(), v.effectiveTotal(), v.credit()))
                    .toList();
            gpa = GradeCalc.gpaOf(items);
        }
        return new MyGradesView(views, gpa, statsService.classRank(studentId), statsService.majorRank(studentId));
    }

    // ---------- 内部工具 ----------

    private record GradeContext(Grade grade, Enrollment enrollment, TeachingClass teachingClass, Course course) {
    }

    private Grade requireGrade(Long gradeId) {
        Grade grade = gradeMapper.selectById(gradeId);
        if (grade == null) {
            throw new BizException("成绩不存在");
        }
        return grade;
    }

    /** 写路径入口：在事务内锁定成绩行，后续状态判断与写入不会被并发请求穿插。 */
    private Grade requireGradeForUpdate(Long gradeId) {
        Grade grade = gradeMapper.selectByIdForUpdate(gradeId);
        if (grade == null) {
            throw new BizException("成绩不存在");
        }
        return grade;
    }

    private GradeContext loadContextForUpdate(Long gradeId) {
        Grade grade = requireGradeForUpdate(gradeId);
        Enrollment enrollment = enrollmentMapper.selectById(grade.getEnrollmentId());
        TeachingClass teachingClass = teachingClassMapper.selectById(enrollment.getTeachingClassId());
        Course course = courseMapper.selectById(teachingClass.getCourseId());
        return new GradeContext(grade, enrollment, teachingClass, course);
    }

    private GradeContext loadContext(Long gradeId) {
        Grade grade = requireGrade(gradeId);
        Enrollment enrollment = enrollmentMapper.selectById(grade.getEnrollmentId());
        TeachingClass teachingClass = teachingClassMapper.selectById(enrollment.getTeachingClassId());
        Course course = courseMapper.selectById(teachingClass.getCourseId());
        return new GradeContext(grade, enrollment, teachingClass, course);
    }

    private Teacher requireTeacher(Long userId) {
        Teacher teacher = teacherMapper.selectOne(new QueryWrapper<Teacher>().eq("user_id", userId));
        if (teacher == null) {
            throw new BizException("当前账号未绑定教师档案");
        }
        return teacher;
    }

    private void requireTeacherOwns(Long userId, TeachingClass teachingClass) {
        Teacher teacher = requireTeacher(userId);
        if (!teacher.getId().equals(teachingClass.getTeacherId())) {
            throw new BizException(403, "无权操作他人教学班的成绩");
        }
    }

    private void requireAdmin(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null || !"ADMIN".equals(user.getRole())) {
            throw new BizException(403, "无权限访问");
        }
    }

    private void validateScores(ScoreInput input) {
        for (BigDecimal score : new BigDecimal[]{input.usualScore(), input.experimentScore(), input.finalScore()}) {
            if (score != null && (score.compareTo(BigDecimal.ZERO) < 0 || score.compareTo(HUNDRED) > 0)) {
                throw new BizException("成绩必须在0到100之间");
            }
        }
    }

    /** 权重为 0 的项免填：即便传了分数也归一为 null 存储。 */
    private ScoreInput normalize(ScoreInput input, Course course) {
        return new ScoreInput(
                course.getUsualWeight() > 0 ? input.usualScore() : null,
                course.getExperimentWeight() > 0 ? input.experimentScore() : null,
                course.getFinalWeight() > 0 ? input.finalScore() : null);
    }

    private void requireComplete(ScoreInput input, Course course, String message) {
        if ((course.getUsualWeight() > 0 && input.usualScore() == null)
                || (course.getExperimentWeight() > 0 && input.experimentScore() == null)
                || (course.getFinalWeight() > 0 && input.finalScore() == null)) {
            throw new BizException(message);
        }
    }

    /** 逐字段留痕：仅值变化的字段写一条 grade_change_log。 */
    private void logChange(Long gradeId, Long operatorId, String field, BigDecimal oldValue, BigDecimal newValue, String reason) {
        if (oldValue == null && newValue == null) {
            return;
        }
        if (oldValue != null && newValue != null && oldValue.compareTo(newValue) == 0) {
            return;
        }
        GradeChangeLog log = new GradeChangeLog();
        log.setGradeId(gradeId);
        log.setOperatorId(operatorId);
        log.setField(field);
        log.setOldValue(oldValue == null ? null : oldValue.toPlainString());
        log.setNewValue(newValue == null ? null : newValue.toPlainString());
        log.setReason(reason);
        log.setCreatedAt(LocalDateTime.now());
        gradeChangeLogMapper.insert(log);
    }

    /** 批量装配视图：成绩→选课→学生/教学班→课程，避免逐行 N+1；studentView=true 时剔除内部驳回理由（修复轮 Important#1）。 */
    private List<GradeView> toViews(List<Grade> grades, boolean studentView) {
        if (grades.isEmpty()) {
            return List.of();
        }
        List<Long> enrollmentIds = grades.stream().map(Grade::getEnrollmentId).distinct().toList();
        Map<Long, Enrollment> enrollmentById = enrollmentMapper.selectList(
                new QueryWrapper<Enrollment>().in("id", enrollmentIds))
                .stream().collect(Collectors.toMap(Enrollment::getId, Function.identity()));
        List<Long> studentIds = enrollmentById.values().stream().map(Enrollment::getStudentId).distinct().toList();
        Map<Long, Student> studentById = studentIds.isEmpty() ? Map.of()
                : studentMapper.selectList(new QueryWrapper<Student>().in("id", studentIds))
                .stream().collect(Collectors.toMap(Student::getId, Function.identity()));
        List<Long> classIds = enrollmentById.values().stream().map(Enrollment::getTeachingClassId).distinct().toList();
        Map<Long, TeachingClass> classById = classIds.isEmpty() ? Map.of()
                : teachingClassMapper.selectList(new QueryWrapper<TeachingClass>().in("id", classIds))
                .stream().collect(Collectors.toMap(TeachingClass::getId, Function.identity()));
        List<Long> courseIds = classById.values().stream().map(TeachingClass::getCourseId).distinct().toList();
        Map<Long, Course> courseById = courseIds.isEmpty() ? Map.of()
                : courseMapper.selectList(new QueryWrapper<Course>().in("id", courseIds))
                .stream().collect(Collectors.toMap(Course::getId, Function.identity()));
        List<GradeView> views = new ArrayList<>();
        for (Grade grade : grades) {
            Enrollment enrollment = enrollmentById.get(grade.getEnrollmentId());
            Student student = enrollment == null ? null : studentById.get(enrollment.getStudentId());
            TeachingClass teachingClass = enrollment == null ? null : classById.get(enrollment.getTeachingClassId());
            Course course = teachingClass == null ? null : courseById.get(teachingClass.getCourseId());
            BigDecimal effective = GradeCalc.effectiveTotal(grade);
            views.add(new GradeView(
                    grade.getId(), grade.getEnrollmentId(),
                    enrollment == null ? null : enrollment.getStudentId(),
                    student == null ? null : student.getStudentNo(),
                    student == null ? null : student.getName(),
                    teachingClass == null ? null : teachingClass.getId(),
                    course == null ? null : course.getId(),
                    course == null ? null : course.getCode(),
                    course == null ? null : course.getName(),
                    course == null ? null : course.getCredit(),
                    grade.getUsualScore(), grade.getExperimentScore(), grade.getFinalScore(),
                    grade.getTotalScore(), grade.getGradePoint(),
                    effective, GradeCalc.pointOf(effective),
                    grade.getStatus(), studentView ? null : grade.getRejectReason(), grade.getMakeupScore(), grade.getIsMakeupPassed(),
                    enrollment == null ? null : enrollment.getIsRetake(),
                    grade.getSubmittedAt(), grade.getPublishedAt()));
        }
        return views;
    }
}
