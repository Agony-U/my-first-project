package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.AppealView;
import com.jxust.grade.dto.ScoreInput;
import com.jxust.grade.entity.Course;
import com.jxust.grade.entity.Enrollment;
import com.jxust.grade.entity.Grade;
import com.jxust.grade.entity.GradeAppeal;
import com.jxust.grade.entity.Student;
import com.jxust.grade.entity.SysUser;
import com.jxust.grade.entity.Teacher;
import com.jxust.grade.entity.TeachingClass;
import com.jxust.grade.mapper.CourseMapper;
import com.jxust.grade.mapper.EnrollmentMapper;
import com.jxust.grade.mapper.GradeAppealMapper;
import com.jxust.grade.mapper.GradeMapper;
import com.jxust.grade.mapper.StudentMapper;
import com.jxust.grade.mapper.SysUserMapper;
import com.jxust.grade.mapper.TeacherMapper;
import com.jxust.grade.mapper.TeachingClassMapper;
import com.jxust.grade.security.LoginUser;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 成绩异议三态：学生提出（每成绩限1条）→教师驳回/认可转教务→教务改分 ACCEPTED 或驳回 REJECTED。 */
@Service
public class AppealService {

    private final GradeAppealMapper gradeAppealMapper;
    private final GradeMapper gradeMapper;
    private final EnrollmentMapper enrollmentMapper;
    private final TeachingClassMapper teachingClassMapper;
    private final TeacherMapper teacherMapper;
    private final StudentMapper studentMapper;
    private final SysUserMapper sysUserMapper;
    private final CourseMapper courseMapper;
    private final GradeService gradeService;

    public AppealService(GradeAppealMapper gradeAppealMapper, GradeMapper gradeMapper,
                         EnrollmentMapper enrollmentMapper, TeachingClassMapper teachingClassMapper,
                         TeacherMapper teacherMapper, StudentMapper studentMapper,
                         SysUserMapper sysUserMapper, CourseMapper courseMapper, GradeService gradeService) {
        this.gradeAppealMapper = gradeAppealMapper;
        this.gradeMapper = gradeMapper;
        this.enrollmentMapper = enrollmentMapper;
        this.teachingClassMapper = teachingClassMapper;
        this.teacherMapper = teacherMapper;
        this.studentMapper = studentMapper;
        this.sysUserMapper = sysUserMapper;
        this.courseMapper = courseMapper;
        this.gradeService = gradeService;
    }

    /** 学生对本人已发布成绩提出异议；grade_appeal.grade_id UNIQUE 保证每成绩限一条。 */
    @Transactional
    public GradeAppeal create(Long studentUserId, Long gradeId, String reason) {
        Student student = studentMapper.selectOne(new QueryWrapper<Student>().eq("user_id", studentUserId));
        if (student == null) {
            throw new BizException("当前账号未绑定学生档案");
        }
        if (reason == null || reason.isBlank()) {
            throw new BizException("异议理由不能为空");
        }
        Grade grade = gradeMapper.selectById(gradeId);
        if (grade == null) {
            throw new BizException("成绩不存在");
        }
        Enrollment enrollment = enrollmentMapper.selectById(grade.getEnrollmentId());
        if (enrollment == null || !student.getId().equals(enrollment.getStudentId())) {
            throw new BizException(403, "无权操作他人成绩");
        }
        if (!"PUBLISHED".equals(grade.getStatus())) {
            throw new BizException("仅已发布成绩可提出异议");
        }
        GradeAppeal existing = gradeAppealMapper.selectOne(new QueryWrapper<GradeAppeal>().eq("grade_id", gradeId));
        if (existing != null) {
            throw new BizException("已提交过异议");
        }
        GradeAppeal appeal = new GradeAppeal();
        appeal.setGradeId(gradeId);
        appeal.setStudentId(student.getId());
        appeal.setReason(reason);
        appeal.setStatus("PENDING");
        appeal.setCreatedAt(LocalDateTime.now());
        try {
            gradeAppealMapper.insert(appeal);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一键冲突等价于已提交过异议
            throw new BizException("已提交过异议");
        }
        return appeal;
    }

    /** 教师处理：驳回→REJECTED（必填答复）；认可→记 teacher_opinion 仍 PENDING 转教务。教师无权改分。 */
    @Transactional
    public GradeAppeal teacherHandle(Long teacherUserId, Long appealId, boolean reject, String text) {
        GradeAppeal appeal = requireAppealForUpdate(appealId);
        requirePending(appeal);
        Teacher teacher = requireTeacher(teacherUserId);
        Grade grade = gradeMapper.selectById(appeal.getGradeId());
        if (grade == null) {
            throw new BizException("成绩不存在");
        }
        Enrollment enrollment = enrollmentMapper.selectById(grade.getEnrollmentId());
        TeachingClass tc = enrollment == null ? null : teachingClassMapper.selectById(enrollment.getTeachingClassId());
        if (tc == null || !teacher.getId().equals(tc.getTeacherId())) {
            throw new BizException(403, "无权处理他人教学班的异议");
        }
        if (appeal.getTeacherOpinion() != null && !appeal.getTeacherOpinion().isBlank()) {
            throw new BizException("教师已认可并转教务，不能重复处理");
        }
        if (reject) {
            if (text == null || text.isBlank()) {
                throw new BizException("驳回必须填写答复");
            }
            appeal.setStatus("REJECTED");
            appeal.setReply(text);
            appeal.setHandlerId(teacherUserId);
            appeal.setHandledAt(LocalDateTime.now());
        } else {
            if (text == null || text.isBlank()) {
                throw new BizException("教师意见不能为空");
            }
            appeal.setTeacherOpinion(text);
        }
        gradeAppealMapper.updateById(appeal);
        return appeal;
    }

    /** 教务处理：认可→先走 changePublished 留痕改分再置 ACCEPTED；驳回→REJECTED（必填答复）。 */
    @Transactional
    public GradeAppeal adminHandle(Long adminUserId, Long appealId, boolean accept, String reply, ScoreInput newScores) {
        requireAdmin(adminUserId);
        GradeAppeal appeal = requireAppealForUpdate(appealId);
        requirePending(appeal);
        if (accept) {
            if (newScores == null) {
                throw new BizException("认可异议必须提供改分分数");
            }
            if (reply == null || reply.isBlank()) {
                throw new BizException("处理答复不能为空");
            }
            gradeService.changePublished(adminUserId, appeal.getGradeId(), newScores, reply);
            appeal.setStatus("ACCEPTED");
        } else {
            if (reply == null || reply.isBlank()) {
                throw new BizException("驳回必须填写答复");
            }
            appeal.setStatus("REJECTED");
        }
        appeal.setReply(reply);
        appeal.setHandlerId(adminUserId);
        appeal.setHandledAt(LocalDateTime.now());
        gradeAppealMapper.updateById(appeal);
        return appeal;
    }

    /** 分页：ADMIN 全量；TEACHER 限本人教学班链路；STUDENT 限本人异议。 */
    public PageResult<AppealView> pageForUser(LoginUser user, String status, int page, int size) {
        QueryWrapper<GradeAppeal> wrapper = new QueryWrapper<>();
        if ("TEACHER".equals(user.role())) {
            Teacher teacher = requireTeacher(user.id());
            List<Long> tcIds = teachingClassMapper.selectList(
                    new QueryWrapper<TeachingClass>().eq("teacher_id", teacher.getId()))
                    .stream().map(TeachingClass::getId).toList();
            if (tcIds.isEmpty()) {
                return PageResult.of(List.of(), 0L, page, size);
            }
            List<Long> enrollmentIds = enrollmentMapper.selectList(
                    new QueryWrapper<Enrollment>().in("teaching_class_id", tcIds))
                    .stream().map(Enrollment::getId).toList();
            if (enrollmentIds.isEmpty()) {
                return PageResult.of(List.of(), 0L, page, size);
            }
            List<Long> gradeIds = gradeMapper.selectList(
                    new QueryWrapper<Grade>().in("enrollment_id", enrollmentIds))
                    .stream().map(Grade::getId).toList();
            if (gradeIds.isEmpty()) {
                return PageResult.of(List.of(), 0L, page, size);
            }
            wrapper.in("grade_id", gradeIds);
        } else if (!"ADMIN".equals(user.role())) {
            Student student = studentMapper.selectOne(new QueryWrapper<Student>().eq("user_id", user.id()));
            if (student == null) {
                throw new BizException("当前账号未绑定学生档案");
            }
            wrapper.eq("student_id", student.getId());
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq("status", status);
        }
        wrapper.orderByDesc("id");
        Page<GradeAppeal> p = gradeAppealMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(toViews(p.getRecords()), p.getTotal(), page, size);
    }

    private List<AppealView> toViews(List<GradeAppeal> appeals) {
        if (appeals.isEmpty()) {
            return List.of();
        }
        Map<Long, Student> students = byId(studentMapper.selectList(new QueryWrapper<Student>().in("id",
                appeals.stream().map(GradeAppeal::getStudentId).collect(Collectors.toSet()))), Student::getId);
        Map<Long, Grade> grades = byId(gradeMapper.selectList(new QueryWrapper<Grade>().in("id",
                appeals.stream().map(GradeAppeal::getGradeId).collect(Collectors.toSet()))), Grade::getId);
        Set<Long> enrollmentIds = grades.values().stream().map(Grade::getEnrollmentId).collect(Collectors.toSet());
        Map<Long, Enrollment> enrollments = enrollmentIds.isEmpty() ? Map.of()
                : byId(enrollmentMapper.selectList(new QueryWrapper<Enrollment>().in("id", enrollmentIds)), Enrollment::getId);
        Set<Long> tcIds = enrollments.values().stream().map(Enrollment::getTeachingClassId).collect(Collectors.toSet());
        Map<Long, TeachingClass> tcs = tcIds.isEmpty() ? Map.of()
                : byId(teachingClassMapper.selectList(new QueryWrapper<TeachingClass>().in("id", tcIds)), TeachingClass::getId);
        Set<Long> courseIds = tcs.values().stream().map(TeachingClass::getCourseId).collect(Collectors.toSet());
        Map<Long, Course> courses = courseIds.isEmpty() ? Map.of()
                : byId(courseMapper.selectList(new QueryWrapper<Course>().in("id", courseIds)), Course::getId);
        List<AppealView> views = new ArrayList<>();
        for (GradeAppeal a : appeals) {
            Student s = students.get(a.getStudentId());
            Grade g = grades.get(a.getGradeId());
            Enrollment e = g == null ? null : enrollments.get(g.getEnrollmentId());
            TeachingClass t = e == null ? null : tcs.get(e.getTeachingClassId());
            Course c = t == null ? null : courses.get(t.getCourseId());
            views.add(new AppealView(a.getId(), a.getGradeId(), a.getStudentId(),
                    s == null ? null : s.getStudentNo(), s == null ? null : s.getName(),
                    c == null ? null : c.getId(), c == null ? null : c.getName(),
                    g == null ? null : g.getTotalScore(),
                    g == null ? null : g.getUsualScore(), g == null ? null : g.getExperimentScore(),
                    g == null ? null : g.getFinalScore(),
                    c == null ? null : c.getUsualWeight(), c == null ? null : c.getExperimentWeight(),
                    c == null ? null : c.getFinalWeight(),
                    a.getReason(), a.getStatus(), a.getTeacherOpinion(), a.getReply(), a.getHandlerId(),
                    a.getCreatedAt(), a.getHandledAt()));
        }
        return views;
    }

    private static <T> Map<Long, T> byId(List<T> list, Function<T, Long> idGetter) {
        return list.stream().collect(Collectors.toMap(idGetter, Function.identity()));
    }

    /** 教师/教务处理都在事务内先锁异议行，确保 PENDING、转教务标记与最终状态检查是串行的。 */
    private GradeAppeal requireAppealForUpdate(Long appealId) {
        GradeAppeal appeal = gradeAppealMapper.selectByIdForUpdate(appealId);
        if (appeal == null) {
            throw new BizException("异议不存在");
        }
        return appeal;
    }

    private static void requirePending(GradeAppeal appeal) {
        if (!"PENDING".equals(appeal.getStatus())) {
            throw new BizException("异议已处理");
        }
    }

    private Teacher requireTeacher(Long teacherUserId) {
        Teacher teacher = teacherMapper.selectOne(new QueryWrapper<Teacher>().eq("user_id", teacherUserId));
        if (teacher == null) {
            throw new BizException("当前账号未绑定教师档案");
        }
        return teacher;
    }

    private void requireAdmin(Long adminUserId) {
        SysUser user = sysUserMapper.selectById(adminUserId);
        if (user == null || !"ADMIN".equals(user.getRole())) {
            throw new BizException(403, "无权限访问");
        }
    }
}
