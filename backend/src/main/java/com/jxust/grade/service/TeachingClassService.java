package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.AvailableClassView;
import com.jxust.grade.dto.TeachingClassForm;
import com.jxust.grade.dto.TeachingClassView;
import com.jxust.grade.entity.ClassInfo;
import com.jxust.grade.entity.Course;
import com.jxust.grade.entity.Enrollment;
import com.jxust.grade.entity.Major;
import com.jxust.grade.entity.Semester;
import com.jxust.grade.entity.Student;
import com.jxust.grade.entity.Teacher;
import com.jxust.grade.entity.TeachingClass;
import com.jxust.grade.mapper.ClassInfoMapper;
import com.jxust.grade.mapper.CourseMapper;
import com.jxust.grade.mapper.EnrollmentMapper;
import com.jxust.grade.mapper.MajorMapper;
import com.jxust.grade.mapper.SemesterMapper;
import com.jxust.grade.mapper.StudentMapper;
import com.jxust.grade.mapper.TeacherMapper;
import com.jxust.grade.mapper.TeachingClassMapper;
import com.jxust.grade.util.ScheduleConflict;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 教学班管理（ADMIN CRUD）与学生可选列表。查询一律 QueryWrapper 字符串列名。 */
@Service
public class TeachingClassService {

    private static final Set<String> STATUSES = Set.of("选课中", "进行中", "已结束");

    private final TeachingClassMapper teachingClassMapper;
    private final EnrollmentMapper enrollmentMapper;
    private final CourseMapper courseMapper;
    private final TeacherMapper teacherMapper;
    private final SemesterMapper semesterMapper;
    private final StudentMapper studentMapper;
    private final ClassInfoMapper classInfoMapper;
    private final MajorMapper majorMapper;

    public TeachingClassService(TeachingClassMapper teachingClassMapper, EnrollmentMapper enrollmentMapper,
                                CourseMapper courseMapper, TeacherMapper teacherMapper,
                                SemesterMapper semesterMapper, StudentMapper studentMapper,
                                ClassInfoMapper classInfoMapper, MajorMapper majorMapper) {
        this.teachingClassMapper = teachingClassMapper;
        this.enrollmentMapper = enrollmentMapper;
        this.courseMapper = courseMapper;
        this.teacherMapper = teacherMapper;
        this.semesterMapper = semesterMapper;
        this.studentMapper = studentMapper;
        this.classInfoMapper = classInfoMapper;
        this.majorMapper = majorMapper;
    }

    public PageResult<TeachingClassView> page(int page, int size, Long semesterId) {
        QueryWrapper<TeachingClass> wrapper = new QueryWrapper<>();
        if (semesterId != null) {
            wrapper.eq("semester_id", semesterId);
        }
        wrapper.orderByDesc("id");
        Page<TeachingClass> result = teachingClassMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(toViews(result.getRecords()), result.getTotal(), page, size);
    }

    /** 教师本人教学班列表（含课程/学期名与已选人数），供成绩录入入口。 */
    public List<TeachingClassView> myClasses(Long teacherUserId) {
        Teacher teacher = teacherMapper.selectOne(new QueryWrapper<Teacher>().eq("user_id", teacherUserId));
        if (teacher == null) {
            throw new BizException(403, "当前账号未绑定教师档案");
        }
        List<TeachingClass> classes = teachingClassMapper.selectList(
                new QueryWrapper<TeachingClass>().eq("teacher_id", teacher.getId()).orderByDesc("id"));
        return toViews(classes);
    }

    public TeachingClass create(TeachingClassForm form) {
        validate(form);
        checkReferences(form);
        checkTeacherConflict(form, null);
        TeachingClass entity = new TeachingClass();
        applyForm(entity, form);
        teachingClassMapper.insert(entity);
        return entity;
    }

    public TeachingClass update(Long id, TeachingClassForm form) {
        TeachingClass entity = getOrThrow(id);
        // final-fix F1：已有选课记录时冻结身份字段，防止换课程/学期/教师破坏选课与成绩链路
        long enrolled = enrollmentMapper.selectCount(
                new QueryWrapper<Enrollment>().eq("teaching_class_id", id));
        if (enrolled > 0 && (!Objects.equals(form.courseId(), entity.getCourseId())
                || !Objects.equals(form.semesterId(), entity.getSemesterId())
                || !Objects.equals(form.teacherId(), entity.getTeacherId()))) {
            throw new BizException(400, "该教学班已有选课记录，不能修改课程、学期或任课教师");
        }
        validate(form);
        checkReferences(form);
        checkTeacherConflict(form, id);
        applyForm(entity, form);
        teachingClassMapper.updateById(entity);
        return entity;
    }

    public void delete(Long id) {
        getOrThrow(id);
        long count = enrollmentMapper.selectCount(
                new QueryWrapper<Enrollment>().eq("teaching_class_id", id));
        if (count > 0) {
            throw new BizException("存在关联数据，无法删除");
        }
        teachingClassMapper.deleteById(id);
    }

    /** 当前学期可选教学班列表，附已选人数与 已选/冲突/归属/满员 标记。 */
    public List<AvailableClassView> available(Long studentId) {
        Semester current = currentSemester();
        if (current == null) {
            return List.of();
        }
        List<TeachingClass> classes = teachingClassMapper.selectList(
                new QueryWrapper<TeachingClass>().eq("semester_id", current.getId()));
        if (classes.isEmpty()) {
            return List.of();
        }
        List<Enrollment> mine = enrollmentMapper.selectList(new QueryWrapper<Enrollment>()
                .eq("student_id", studentId).eq("status", "SELECTED"));
        List<Long> mineIds = mine.stream().map(Enrollment::getTeachingClassId).distinct().toList();
        List<TeachingClass> myClasses = mineIds.isEmpty() ? List.of()
                : teachingClassMapper.selectBatchIds(mineIds).stream()
                        .filter(tc -> Objects.equals(tc.getSemesterId(), current.getId())).toList();
        Long studentDept = resolveStudentDepartment(studentId);
        Map<Long, Course> courseMap = batchCourses(classes);
        Map<Long, Teacher> teacherMap = batchTeachers(classes);
        List<AvailableClassView> views = new ArrayList<>();
        for (TeachingClass tc : classes) {
            long selectedCount = enrollmentMapper.selectCount(new QueryWrapper<Enrollment>()
                    .eq("teaching_class_id", tc.getId()).eq("status", "SELECTED"));
            boolean enrolled = mineIds.contains(tc.getId());
            boolean conflict = myClasses.stream().anyMatch(other ->
                    !Objects.equals(other.getId(), tc.getId()) && ScheduleConflict.overlaps(
                            tc.getDayOfWeek(), tc.getStartSection(), tc.getEndSection(),
                            other.getDayOfWeek(), other.getStartSection(), other.getEndSection()));
            Course course = courseMap.get(tc.getCourseId());
            boolean eligible = course != null && (isPublic(course.getCategory())
                    || (studentDept != null && studentDept.equals(course.getDepartmentId())));
            boolean full = tc.getCapacity() != null && selectedCount >= tc.getCapacity();
            Teacher teacher = teacherMap.get(tc.getTeacherId());
            views.add(new AvailableClassView(tc.getId(), tc.getCourseId(),
                    course == null ? null : course.getName(), course == null ? null : course.getCode(),
                    course == null ? null : course.getCredit(), course == null ? null : course.getCategory(),
                    tc.getTeacherId(), teacher == null ? null : teacher.getName(),
                    tc.getCapacity(), selectedCount, tc.getDayOfWeek(), tc.getStartSection(), tc.getEndSection(),
                    tc.getWeeks(), tc.getLocation(), tc.getStatus(), enrolled, conflict, eligible, full));
        }
        return views;
    }

    private Semester currentSemester() {
        return semesterMapper.selectOne(new QueryWrapper<Semester>().eq("is_current", 1).last("LIMIT 1"));
    }

    private void validate(TeachingClassForm form) {
        if (form.capacity() == null || form.capacity() <= 0) {
            throw new BizException("容量必须大于0");
        }
        if (form.dayOfWeek() == null || form.dayOfWeek() < 1 || form.dayOfWeek() > 7) {
            throw new BizException("星期几必须在1到7之间");
        }
        if (form.startSection() == null || form.startSection() < 1 || form.startSection() > 12
                || form.endSection() == null || form.endSection() < 1 || form.endSection() > 12) {
            throw new BizException("节次必须在1到12之间");
        }
        if (form.startSection() > form.endSection()) {
            throw new BizException("开始节次不能晚于结束节次");
        }
        if (form.weeks() == null || form.weeks().isBlank()) {
            throw new BizException("上课周次不能为空");
        }
        if (form.status() != null && !form.status().isBlank() && !STATUSES.contains(form.status())) {
            throw new BizException("教学班状态不合法");
        }
    }

    private void checkReferences(TeachingClassForm form) {
        if (courseMapper.selectById(form.courseId()) == null) {
            throw new BizException("课程不存在");
        }
        if (teacherMapper.selectById(form.teacherId()) == null) {
            throw new BizException("教师不存在");
        }
        if (semesterMapper.selectById(form.semesterId()) == null) {
            throw new BizException("学期不存在");
        }
    }

    /** 同学期同教师其它教学班时间冲突拒绝；更新时排除自身。 */
    private void checkTeacherConflict(TeachingClassForm form, Long excludeId) {
        List<TeachingClass> candidates = teachingClassMapper.selectList(new QueryWrapper<TeachingClass>()
                .eq("teacher_id", form.teacherId())
                .eq("semester_id", form.semesterId())
                .eq("day_of_week", form.dayOfWeek())
                .le("start_section", form.endSection())
                .ge("end_section", form.startSection()));
        for (TeachingClass other : candidates) {
            if (excludeId != null && Objects.equals(other.getId(), excludeId)) {
                continue;
            }
            if (ScheduleConflict.overlaps(form.dayOfWeek(), form.startSection(), form.endSection(),
                    other.getDayOfWeek(), other.getStartSection(), other.getEndSection())) {
                throw new BizException("教师上课时间冲突");
            }
        }
    }

    private void applyForm(TeachingClass entity, TeachingClassForm form) {
        entity.setCourseId(form.courseId());
        entity.setTeacherId(form.teacherId());
        entity.setSemesterId(form.semesterId());
        entity.setCapacity(form.capacity());
        entity.setDayOfWeek(form.dayOfWeek());
        entity.setStartSection(form.startSection());
        entity.setEndSection(form.endSection());
        entity.setWeeks(form.weeks());
        entity.setLocation(form.location());
        entity.setStatus(form.status() == null || form.status().isBlank() ? "选课中" : form.status());
    }

    private TeachingClass getOrThrow(Long id) {
        TeachingClass entity = teachingClassMapper.selectById(id);
        if (entity == null) {
            throw new BizException("教学班不存在");
        }
        return entity;
    }

    private List<TeachingClassView> toViews(List<TeachingClass> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Map<Long, Course> courseMap = batchCourses(records);
        Map<Long, Teacher> teacherMap = batchTeachers(records);
        List<Long> semesterIds = records.stream().map(TeachingClass::getSemesterId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Semester> semesterMap = semesterIds.isEmpty() ? Map.of()
                : semesterMapper.selectBatchIds(semesterIds).stream()
                        .collect(Collectors.toMap(Semester::getId, Function.identity()));
        List<TeachingClassView> views = new ArrayList<>();
        for (TeachingClass tc : records) {
            long selectedCount = enrollmentMapper.selectCount(new QueryWrapper<Enrollment>()
                    .eq("teaching_class_id", tc.getId()).eq("status", "SELECTED"));
            Course course = courseMap.get(tc.getCourseId());
            Teacher teacher = teacherMap.get(tc.getTeacherId());
            Semester semester = semesterMap.get(tc.getSemesterId());
            views.add(new TeachingClassView(tc.getId(), tc.getCourseId(),
                    course == null ? null : course.getName(), course == null ? null : course.getCode(),
                    course == null ? null : course.getCredit(), course == null ? null : course.getCategory(),
                    tc.getTeacherId(), teacher == null ? null : teacher.getName(),
                    tc.getSemesterId(), semester == null ? null : semester.getName(),
                    tc.getCapacity(), selectedCount, tc.getDayOfWeek(), tc.getStartSection(), tc.getEndSection(),
                    tc.getWeeks(), tc.getLocation(), tc.getStatus()));
        }
        return views;
    }

    private Map<Long, Course> batchCourses(List<TeachingClass> records) {
        List<Long> ids = records.stream().map(TeachingClass::getCourseId)
                .filter(Objects::nonNull).distinct().toList();
        return ids.isEmpty() ? Map.of() : courseMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity()));
    }

    private Map<Long, Teacher> batchTeachers(List<TeachingClass> records) {
        List<Long> ids = records.stream().map(TeachingClass::getTeacherId)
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
