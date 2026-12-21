package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.EnrollmentView;
import com.jxust.grade.dto.ScheduleItem;
import com.jxust.grade.dto.ScheduleView;
import com.jxust.grade.entity.ClassInfo;
import com.jxust.grade.entity.Course;
import com.jxust.grade.entity.Enrollment;
import com.jxust.grade.entity.Grade;
import com.jxust.grade.entity.Major;
import com.jxust.grade.entity.Semester;
import com.jxust.grade.entity.Student;
import com.jxust.grade.entity.Teacher;
import com.jxust.grade.entity.TeachingClass;
import com.jxust.grade.mapper.ClassInfoMapper;
import com.jxust.grade.mapper.CourseMapper;
import com.jxust.grade.mapper.EnrollmentMapper;
import com.jxust.grade.mapper.GradeMapper;
import com.jxust.grade.mapper.MajorMapper;
import com.jxust.grade.mapper.SemesterMapper;
import com.jxust.grade.mapper.StudentMapper;
import com.jxust.grade.mapper.TeacherMapper;
import com.jxust.grade.mapper.TeachingClassMapper;
import com.jxust.grade.security.LoginUser;
import com.jxust.grade.util.ScheduleConflict;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 选课/退选核心规则。规则顺序：①窗口 ②容量 ③时间冲突 ④重复 ⑤归属 ⑥重修标记。
 * UNIQUE(student_id, teaching_class_id)：退选后重选复用原记录（复活），并发插入靠唯一约束兜底。
 */
@Service
public class EnrollmentService {

    private final EnrollmentMapper enrollmentMapper;
    private final TeachingClassMapper teachingClassMapper;
    private final SemesterMapper semesterMapper;
    private final CourseMapper courseMapper;
    private final TeacherMapper teacherMapper;
    private final StudentMapper studentMapper;
    private final ClassInfoMapper classInfoMapper;
    private final MajorMapper majorMapper;
    private final GradeMapper gradeMapper;

    public EnrollmentService(EnrollmentMapper enrollmentMapper, TeachingClassMapper teachingClassMapper,
                             SemesterMapper semesterMapper, CourseMapper courseMapper,
                             TeacherMapper teacherMapper, StudentMapper studentMapper,
                             ClassInfoMapper classInfoMapper, MajorMapper majorMapper,
                             GradeMapper gradeMapper) {
        this.enrollmentMapper = enrollmentMapper;
        this.teachingClassMapper = teachingClassMapper;
        this.semesterMapper = semesterMapper;
        this.courseMapper = courseMapper;
        this.teacherMapper = teacherMapper;
        this.studentMapper = studentMapper;
        this.classInfoMapper = classInfoMapper;
        this.majorMapper = majorMapper;
        this.gradeMapper = gradeMapper;
    }

    @Transactional
    public Enrollment select(Long studentId, Long teachingClassId) {
        // 先 FOR UPDATE 锁教学班行：同班并发 select 在此串行化，容量预检不再竞态（Task12 并发硬化）
        TeachingClass tc = teachingClassMapper.selectByIdForUpdate(teachingClassId);
        if (tc == null) {
            throw new BizException("教学班不存在");
        }
        // ① 选课时间窗口（当前学期且窗口已配置、当前时刻在窗口内）
        checkWindow(semesterMapper.selectById(tc.getSemesterId()));
        // ② 容量：count 预判（select() 首句 selectByIdForUpdate 行锁已串行化同班并发，count 准确；UNIQUE 仅兜底同生重复）
        long selectedCount = enrollmentMapper.selectCount(new QueryWrapper<Enrollment>()
                .eq("teaching_class_id", tc.getId()).eq("status", "SELECTED"));
        if (tc.getCapacity() != null && selectedCount >= tc.getCapacity()) {
            throw new BizException("容量已满");
        }
        // ③ 时间冲突：同学期该生已 SELECTED 的其它教学班，同天节次区间重叠（含端点相等）
        List<Enrollment> selected = enrollmentMapper.selectList(new QueryWrapper<Enrollment>()
                .eq("student_id", studentId).eq("status", "SELECTED"));
        if (!selected.isEmpty()) {
            List<Long> ids = selected.stream().map(Enrollment::getTeachingClassId).distinct().toList();
            for (TeachingClass other : teachingClassMapper.selectBatchIds(ids)) {
                if (Objects.equals(other.getId(), tc.getId())
                        || !Objects.equals(other.getSemesterId(), tc.getSemesterId())) {
                    continue;
                }
                if (ScheduleConflict.overlaps(tc.getDayOfWeek(), tc.getStartSection(), tc.getEndSection(),
                        other.getDayOfWeek(), other.getStartSection(), other.getEndSection())) {
                    throw new BizException("上课时间冲突");
                }
            }
        }
        // ④ 重复：既有 SELECTED 拒绝；WITHDRAWN 记录后面复活（UNIQUE 占位，不能新插入）
        Enrollment existing = findExisting(studentId, tc.getId());
        if (existing != null && "SELECTED".equals(existing.getStatus())) {
            throw new BizException("已选过该教学班");
        }
        // ⑤ 归属：公共课全校可选；专业课限开课学院（student→class→major→department）
        Course course = courseMapper.selectById(tc.getCourseId());
        if (course == null) {
            throw new BizException("课程不存在");
        }
        if (!isPublic(course.getCategory())) {
            Long studentDept = resolveStudentDepartment(studentId);
            if (studentDept == null || !studentDept.equals(course.getDepartmentId())) {
                throw new BizException("该课程仅限开课学院学生选修");
            }
        }
        // ⑥ 重修：曾修同 course_id 已发布不及格（含补考未过）→ is_retake=1
        int isRetake = enrollmentMapper.countFailedPublished(studentId, tc.getCourseId()) > 0 ? 1 : 0;
        if (existing != null) {
            existing.setStatus("SELECTED");
            existing.setIsRetake(isRetake);
            existing.setSelectedAt(LocalDateTime.now());
            enrollmentMapper.updateById(existing);
            ensureDraftGrade(existing.getId());
            return existing;
        }
        Enrollment enrollment = new Enrollment();
        enrollment.setStudentId(studentId);
        enrollment.setTeachingClassId(tc.getId());
        enrollment.setStatus("SELECTED");
        enrollment.setIsRetake(isRetake);
        enrollment.setSelectedAt(LocalDateTime.now());
        try {
            enrollmentMapper.insert(enrollment);
        } catch (DuplicateKeyException ex) {
            // 唯一约束命中=同一学生并发重复选；重查已有记录→重复。
            // 容量已由 select() 首句 selectByIdForUpdate 行锁串行化守卫；此 catch 仅兜底同生并发重复的 UNIQUE 竞态（查不到记录时统一拒绝回滚）。
            if (findExisting(studentId, tc.getId()) != null) {
                throw new BizException("已选过该教学班");
            }
            throw new BizException("容量已满");
        }
        ensureDraftGrade(enrollment.getId());
        return enrollment;
    }

    @Transactional
    public void withdraw(Long studentId, Long enrollmentId) {
        Enrollment enrollment = enrollmentMapper.selectById(enrollmentId);
        if (enrollment == null) {
            throw new BizException("选课记录不存在");
        }
        if (!Objects.equals(enrollment.getStudentId(), studentId)) {
            throw new BizException(403, "无权操作他人选课记录");
        }
        if ("WITHDRAWN".equals(enrollment.getStatus())) {
            throw new BizException("该选课已退选");
        }
        TeachingClass tc = teachingClassMapper.selectById(enrollment.getTeachingClassId());
        if (tc == null) {
            throw new BizException("教学班不存在");
        }
        checkWindow(semesterMapper.selectById(tc.getSemesterId()));
        String gradeStatus = enrollmentMapper.findGradeStatus(enrollment.getId());
        if (gradeStatus != null && !"DRAFT".equals(gradeStatus)) {
            throw new BizException("成绩已提交，不可退选");
        }
        enrollment.setStatus("WITHDRAWN");
        enrollmentMapper.updateById(enrollment);
        // 退选仅允许无成绩或 DRAFT（上方已校验），删除随选课创建的草稿成绩，复活时再补建
        gradeMapper.delete(new QueryWrapper<Grade>().eq("enrollment_id", enrollment.getId()));
    }

    public List<EnrollmentView> myEnrollments(Long studentId) {
        List<Enrollment> records = enrollmentMapper.selectList(new QueryWrapper<Enrollment>()
                .eq("student_id", studentId).orderByDesc("id"));
        return toViews(records);
    }

    /** 当前学期课表：周节次网格数据。 */
    public ScheduleView schedule(Long studentId) {
        Semester current = semesterMapper.selectOne(
                new QueryWrapper<Semester>().eq("is_current", 1).last("LIMIT 1"));
        if (current == null) {
            return new ScheduleView(null, List.of());
        }
        List<Enrollment> mine = enrollmentMapper.selectList(new QueryWrapper<Enrollment>()
                .eq("student_id", studentId).eq("status", "SELECTED"));
        if (mine.isEmpty()) {
            return new ScheduleView(current.getName(), List.of());
        }
        List<Long> ids = mine.stream().map(Enrollment::getTeachingClassId).distinct().toList();
        Map<Long, TeachingClass> classMap = teachingClassMapper.selectBatchIds(ids).stream()
                .filter(tc -> Objects.equals(tc.getSemesterId(), current.getId()))
                .collect(Collectors.toMap(TeachingClass::getId, Function.identity()));
        Map<Long, Course> courseMap = batchCourses(classMap.values().stream().toList());
        Map<Long, Teacher> teacherMap = batchTeachers(classMap.values().stream().toList());
        List<ScheduleItem> items = new ArrayList<>();
        for (Enrollment e : mine) {
            TeachingClass tc = classMap.get(e.getTeachingClassId());
            if (tc == null) {
                continue;
            }
            Course course = courseMap.get(tc.getCourseId());
            Teacher teacher = teacherMap.get(tc.getTeacherId());
            items.add(new ScheduleItem(e.getId(), tc.getId(),
                    course == null ? null : course.getName(), teacher == null ? null : teacher.getName(),
                    tc.getDayOfWeek(), tc.getStartSection(), tc.getEndSection(), tc.getWeeks(), tc.getLocation()));
        }
        return new ScheduleView(current.getName(), items);
    }

    /** 管理分页：ADMIN 可按教学班/学生过滤；TEACHER 仅限本人教学班，越权 403。 */
    public PageResult<EnrollmentView> pageForUser(int page, int size, Long teachingClassId,
                                                  Long studentId, LoginUser user) {
        QueryWrapper<Enrollment> wrapper = new QueryWrapper<>();
        if ("TEACHER".equals(user.role())) {
            Teacher teacher = teacherMapper.selectOne(
                    new QueryWrapper<Teacher>().eq("user_id", user.id()));
            if (teacher == null) {
                throw new BizException(403, "当前账号未绑定教师档案");
            }
            List<Long> ownIds = teachingClassMapper.selectList(new QueryWrapper<TeachingClass>()
                            .eq("teacher_id", teacher.getId())).stream()
                    .map(TeachingClass::getId).toList();
            if (teachingClassId != null) {
                if (!ownIds.contains(teachingClassId)) {
                    throw new BizException(403, "无权查看他人教学班");
                }
                wrapper.eq("teaching_class_id", teachingClassId);
            } else {
                if (ownIds.isEmpty()) {
                    return PageResult.of(List.of(), 0, page, size);
                }
                wrapper.in("teaching_class_id", ownIds);
            }
        } else if (teachingClassId != null) {
            wrapper.eq("teaching_class_id", teachingClassId);
        }
        if (studentId != null) {
            wrapper.eq("student_id", studentId);
        }
        wrapper.orderByDesc("id");
        Page<Enrollment> result = enrollmentMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(toViews(result.getRecords()), result.getTotal(), page, size);
    }

    /** 成绩随选课自动创建：插入/复活后确保存在 DRAFT 成绩；已有成绩保留原样（不覆盖已录分数）。 */
    private void ensureDraftGrade(Long enrollmentId) {
        Grade existing = gradeMapper.selectOne(new QueryWrapper<Grade>().eq("enrollment_id", enrollmentId));
        if (existing != null) {
            return;
        }
        Grade grade = new Grade();
        grade.setEnrollmentId(enrollmentId);
        grade.setStatus("DRAFT");
        try {
            gradeMapper.insert(grade);
        } catch (DuplicateKeyException e) {
            // 修复轮2 Minor#3：grade 唯一键仅 PK id（insert 时 auto-null 不冲突）+ uk_grade_enrollment，
            // 本 insert 抛唯一键冲突即证明该 enrollment_id 已有 grade（并发复活另一线程已建），直接返回保持幂等。
            // 不重查：MySQL 默认 REPEATABLE READ 下同事务共享 read view，重查必然仍 null。
            return;
        }
    }

    private Enrollment findExisting(Long studentId, Long teachingClassId) {
        return enrollmentMapper.selectOne(new QueryWrapper<Enrollment>()
                .eq("student_id", studentId).eq("teaching_class_id", teachingClassId));
    }

    private void checkWindow(Semester semester) {
        if (semester == null || !Integer.valueOf(1).equals(semester.getIsCurrent())
                || semester.getSelectionStart() == null || semester.getSelectionEnd() == null) {
            throw new BizException("不在选课时间窗口内");
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(semester.getSelectionStart()) || now.isAfter(semester.getSelectionEnd())) {
            throw new BizException("不在选课时间窗口内");
        }
    }

    private List<EnrollmentView> toViews(List<Enrollment> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        List<Long> studentIds = records.stream().map(Enrollment::getStudentId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Student> studentMap = studentIds.isEmpty() ? Map.of()
                : studentMapper.selectBatchIds(studentIds).stream()
                        .collect(Collectors.toMap(Student::getId, Function.identity()));
        List<Long> classIds = records.stream().map(Enrollment::getTeachingClassId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, TeachingClass> classMap = classIds.isEmpty() ? Map.of()
                : teachingClassMapper.selectBatchIds(classIds).stream()
                        .collect(Collectors.toMap(TeachingClass::getId, Function.identity()));
        List<TeachingClass> classes = classMap.values().stream().toList();
        Map<Long, Course> courseMap = batchCourses(classes);
        Map<Long, Teacher> teacherMap = batchTeachers(classes);
        List<Long> semesterIds = classes.stream().map(TeachingClass::getSemesterId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Semester> semesterMap = semesterIds.isEmpty() ? Map.of()
                : semesterMapper.selectBatchIds(semesterIds).stream()
                        .collect(Collectors.toMap(Semester::getId, Function.identity()));
        List<EnrollmentView> views = new ArrayList<>();
        for (Enrollment e : records) {
            Student student = studentMap.get(e.getStudentId());
            TeachingClass tc = classMap.get(e.getTeachingClassId());
            Course course = tc == null ? null : courseMap.get(tc.getCourseId());
            Teacher teacher = tc == null ? null : teacherMap.get(tc.getTeacherId());
            Semester semester = tc == null ? null : semesterMap.get(tc.getSemesterId());
            views.add(new EnrollmentView(e.getId(), e.getStudentId(),
                    student == null ? null : student.getStudentNo(), student == null ? null : student.getName(),
                    e.getTeachingClassId(), tc == null ? null : tc.getCourseId(),
                    course == null ? null : course.getName(), course == null ? null : course.getCode(),
                    teacher == null ? null : teacher.getName(),
                    tc == null ? null : tc.getSemesterId(), semester == null ? null : semester.getName(),
                    tc == null ? null : tc.getDayOfWeek(), tc == null ? null : tc.getStartSection(),
                    tc == null ? null : tc.getEndSection(), tc == null ? null : tc.getWeeks(),
                    tc == null ? null : tc.getLocation(), e.getStatus(), e.getIsRetake(), e.getSelectedAt()));
        }
        return views;
    }

    private Map<Long, Course> batchCourses(List<TeachingClass> classes) {
        List<Long> ids = classes.stream().map(TeachingClass::getCourseId)
                .filter(Objects::nonNull).distinct().toList();
        return ids.isEmpty() ? Map.of() : courseMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity()));
    }

    private Map<Long, Teacher> batchTeachers(List<TeachingClass> classes) {
        List<Long> ids = classes.stream().map(TeachingClass::getTeacherId)
                .filter(Objects::nonNull).distinct().toList();
        return ids.isEmpty() ? Map.of() : teacherMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Teacher::getId, Function.identity()));
    }

    private Long resolveStudentDepartment(Long studentId) {
        Student student = studentMapper.selectById(studentId);
        if (student == null || student.getClassId() == null) {
            return null;
        }
        ClassInfo classInfo = classInfoMapper.selectById(student.getClassId());
        if (classInfo == null || classInfo.getMajorId() == null) {
            return null;
        }
        Major major = majorMapper.selectById(classInfo.getMajorId());
        return major == null ? null : major.getDepartmentId();
    }

    private boolean isPublic(String category) {
        return "PUBLIC_REQUIRED".equals(category) || "PUBLIC_ELECTIVE".equals(category);
    }
}
