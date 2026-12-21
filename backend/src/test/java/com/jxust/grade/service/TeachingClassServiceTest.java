package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.AvailableClassView;
import com.jxust.grade.dto.TeachingClassForm;
import com.jxust.grade.dto.TeachingClassView;
import com.jxust.grade.common.PageResult;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * TeachingClassService 纯单元测试：参数边界、教师时间冲突（含排除自身）、
 * 删除保护、分页包装、学生可选列表标记（已选/冲突/归属/满员）。
 */
class TeachingClassServiceTest {

    private TeachingClassMapper teachingClassMapper;
    private EnrollmentMapper enrollmentMapper;
    private CourseMapper courseMapper;
    private TeacherMapper teacherMapper;
    private SemesterMapper semesterMapper;
    private StudentMapper studentMapper;
    private ClassInfoMapper classInfoMapper;
    private MajorMapper majorMapper;
    private TeachingClassService teachingClassService;

    @BeforeEach
    void setUp() {
        teachingClassMapper = mock(TeachingClassMapper.class);
        enrollmentMapper = mock(EnrollmentMapper.class);
        courseMapper = mock(CourseMapper.class);
        teacherMapper = mock(TeacherMapper.class);
        semesterMapper = mock(SemesterMapper.class);
        studentMapper = mock(StudentMapper.class);
        classInfoMapper = mock(ClassInfoMapper.class);
        majorMapper = mock(MajorMapper.class);

        when(courseMapper.selectById(1L)).thenReturn(course(1L, "PUBLIC_REQUIRED", 4L));
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        teacher.setName("赵敏");
        when(teacherMapper.selectById(1L)).thenReturn(teacher);
        Semester semester = new Semester();
        semester.setId(1L);
        semester.setName("2026-2027-1");
        semester.setIsCurrent(1);
        semester.setSelectionStart(LocalDateTime.now().minusDays(1));
        semester.setSelectionEnd(LocalDateTime.now().plusDays(1));
        when(semesterMapper.selectById(1L)).thenReturn(semester);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of());
        when(teachingClassMapper.insert(any(TeachingClass.class))).thenAnswer(inv -> {
            inv.getArgument(0, TeachingClass.class).setId(10L);
            return 1;
        });
        teachingClassService = new TeachingClassService(teachingClassMapper, enrollmentMapper, courseMapper,
                teacherMapper, semesterMapper, studentMapper, classInfoMapper, majorMapper);
    }

    private Course course(Long id, String category, Long departmentId) {
        Course c = new Course();
        c.setId(id);
        c.setCode("C" + id);
        c.setName("课程" + id);
        c.setCredit(new BigDecimal("4.0"));
        c.setCategory(category);
        c.setDepartmentId(departmentId);
        return c;
    }

    private TeachingClassForm form(Integer capacity, Integer day, Integer start, Integer end) {
        return new TeachingClassForm(1L, 1L, 1L, capacity, day, start, end, "1-16周", "A101", "选课中");
    }

    private TeachingClass teachingClass(Long id, Long courseId, int day, int start, int end, int capacity) {
        TeachingClass tc = new TeachingClass();
        tc.setId(id);
        tc.setCourseId(courseId);
        tc.setTeacherId(1L);
        tc.setSemesterId(1L);
        tc.setCapacity(capacity);
        tc.setDayOfWeek(day);
        tc.setStartSection(start);
        tc.setEndSection(end);
        tc.setWeeks("1-16周");
        tc.setStatus("选课中");
        return tc;
    }

    // ---------- 创建参数边界 ----------

    @Test
    void createValidSucceeds() {
        TeachingClass created = teachingClassService.create(form(30, 1, 1, 2));
        assertThat(created.getId()).isEqualTo(10L);
        assertThat(created.getStatus()).isEqualTo("选课中");
        verify(teachingClassMapper).insert(any(TeachingClass.class));
    }

    @Test
    void createZeroCapacityThrows() {
        assertThatThrownBy(() -> teachingClassService.create(form(0, 1, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("容量必须大于0");
        verify(teachingClassMapper, never()).insert(any(TeachingClass.class));
    }

    @Test
    void createNullCapacityThrows() {
        assertThatThrownBy(() -> teachingClassService.create(form(null, 1, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("容量必须大于0");
    }

    @Test
    void createNegativeCapacityThrows() {
        // 负容量同样拒绝（reviewer Minor-3 补覆盖）
        assertThatThrownBy(() -> teachingClassService.create(form(-5, 1, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("容量必须大于0");
        verify(teachingClassMapper, never()).insert(any(TeachingClass.class));
    }

    @Test
    void createDayOutOfRangeThrows() {
        assertThatThrownBy(() -> teachingClassService.create(form(30, 0, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("星期几必须在1到7之间");
        assertThatThrownBy(() -> teachingClassService.create(form(30, 8, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("星期几必须在1到7之间");
    }

    @Test
    void createSectionOutOfRangeThrows() {
        assertThatThrownBy(() -> teachingClassService.create(form(30, 1, 0, 2)))
                .isInstanceOf(BizException.class).hasMessage("节次必须在1到12之间");
        assertThatThrownBy(() -> teachingClassService.create(form(30, 1, 1, 13)))
                .isInstanceOf(BizException.class).hasMessage("节次必须在1到12之间");
    }

    @Test
    void createStartAfterEndThrows() {
        assertThatThrownBy(() -> teachingClassService.create(form(30, 1, 5, 2)))
                .isInstanceOf(BizException.class).hasMessage("开始节次不能晚于结束节次");
    }

    @Test
    void createBlankWeeksThrows() {
        TeachingClassForm f = new TeachingClassForm(1L, 1L, 1L, 30, 1, 1, 2, " ", "A101", "选课中");
        assertThatThrownBy(() -> teachingClassService.create(f))
                .isInstanceOf(BizException.class).hasMessage("上课周次不能为空");
    }

    @Test
    void createInvalidStatusThrows() {
        TeachingClassForm f = new TeachingClassForm(1L, 1L, 1L, 30, 1, 1, 2, "1-16周", "A101", "OPEN");
        assertThatThrownBy(() -> teachingClassService.create(f))
                .isInstanceOf(BizException.class).hasMessage("教学班状态不合法");
    }

    @Test
    void createMissingCourseThrows() {
        when(courseMapper.selectById(1L)).thenReturn(null);
        assertThatThrownBy(() -> teachingClassService.create(form(30, 1, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("课程不存在");
    }

    @Test
    void createMissingTeacherThrows() {
        when(teacherMapper.selectById(1L)).thenReturn(null);
        assertThatThrownBy(() -> teachingClassService.create(form(30, 1, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("教师不存在");
    }

    @Test
    void createMissingSemesterThrows() {
        when(semesterMapper.selectById(1L)).thenReturn(null);
        assertThatThrownBy(() -> teachingClassService.create(form(30, 1, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("学期不存在");
    }

    // ---------- 教师时间冲突 ----------

    @Test
    void createTeacherTimeConflictThrows() {
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(teachingClass(11L, 2L, 1, 2, 3, 30)));
        assertThatThrownBy(() -> teachingClassService.create(form(30, 1, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("教师上课时间冲突");
        verify(teachingClassMapper, never()).insert(any(TeachingClass.class));
    }

    @Test
    void createAdjacentSectionsNoConflict() {
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(teachingClass(11L, 2L, 1, 3, 4, 30)));
        teachingClassService.create(form(30, 1, 1, 2));
        verify(teachingClassMapper).insert(any(TeachingClass.class));
    }

    @Test
    void updateExcludesSelfFromConflictCheck() {
        when(teachingClassMapper.selectById(10L)).thenReturn(teachingClass(10L, 1L, 1, 1, 2, 30));
        // 冲突查询返回自身（同时间）→ 排除自身后无冲突，更新成功
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(teachingClass(10L, 1L, 1, 1, 2, 30)));
        TeachingClass updated = teachingClassService.update(10L, form(50, 1, 1, 2));
        assertThat(updated.getCapacity()).isEqualTo(50);
        verify(teachingClassMapper).updateById(any(TeachingClass.class));
    }

    @Test
    void updateMissingThrows() {
        when(teachingClassMapper.selectById(99L)).thenReturn(null);
        assertThatThrownBy(() -> teachingClassService.update(99L, form(30, 1, 1, 2)))
                .isInstanceOf(BizException.class).hasMessage("教学班不存在");
    }

    // ---------- final-fix F1：已有选课记录时冻结身份字段（课程/学期/任课教师） ----------

    @Test
    void updateWithEnrollmentsChangingCourseThrows() {
        when(teachingClassMapper.selectById(10L)).thenReturn(teachingClass(10L, 1L, 1, 1, 2, 30));
        when(enrollmentMapper.selectCount(any())).thenReturn(1L);
        TeachingClassForm f = new TeachingClassForm(2L, 1L, 1L, 30, 1, 1, 2, "1-16周", "A101", "选课中");
        BizException ex = catchThrowableOfType(() -> teachingClassService.update(10L, f), BizException.class);
        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex).hasMessage("该教学班已有选课记录，不能修改课程、学期或任课教师");
        verify(teachingClassMapper, never()).updateById(any(TeachingClass.class));
    }

    @Test
    void updateWithEnrollmentsChangingSemesterThrows() {
        when(teachingClassMapper.selectById(10L)).thenReturn(teachingClass(10L, 1L, 1, 1, 2, 30));
        when(enrollmentMapper.selectCount(any())).thenReturn(1L);
        TeachingClassForm f = new TeachingClassForm(1L, 1L, 2L, 30, 1, 1, 2, "1-16周", "A101", "选课中");
        BizException ex = catchThrowableOfType(() -> teachingClassService.update(10L, f), BizException.class);
        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex).hasMessage("该教学班已有选课记录，不能修改课程、学期或任课教师");
        verify(teachingClassMapper, never()).updateById(any(TeachingClass.class));
    }

    @Test
    void updateWithEnrollmentsChangingTeacherThrows() {
        when(teachingClassMapper.selectById(10L)).thenReturn(teachingClass(10L, 1L, 1, 1, 2, 30));
        when(enrollmentMapper.selectCount(any())).thenReturn(1L);
        TeachingClassForm f = new TeachingClassForm(1L, 2L, 1L, 30, 1, 1, 2, "1-16周", "A101", "选课中");
        BizException ex = catchThrowableOfType(() -> teachingClassService.update(10L, f), BizException.class);
        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex).hasMessage("该教学班已有选课记录，不能修改课程、学期或任课教师");
        verify(teachingClassMapper, never()).updateById(any(TeachingClass.class));
    }

    @Test
    void updateWithEnrollmentsChangingCapacityAndLocationSucceeds() {
        when(teachingClassMapper.selectById(10L)).thenReturn(teachingClass(10L, 1L, 1, 1, 2, 30));
        when(enrollmentMapper.selectCount(any())).thenReturn(1L);
        TeachingClassForm f = new TeachingClassForm(1L, 1L, 1L, 50, 1, 1, 2, "1-16周", "B202", "选课中");
        TeachingClass updated = teachingClassService.update(10L, f);
        assertThat(updated.getCapacity()).isEqualTo(50);
        assertThat(updated.getLocation()).isEqualTo("B202");
        verify(teachingClassMapper).updateById(any(TeachingClass.class));
    }

    @Test
    void updateWithoutEnrollmentsChangingCourseSucceeds() {
        when(teachingClassMapper.selectById(10L)).thenReturn(teachingClass(10L, 1L, 1, 1, 2, 30));
        when(enrollmentMapper.selectCount(any())).thenReturn(0L);
        when(courseMapper.selectById(2L)).thenReturn(course(2L, "PUBLIC_REQUIRED", 4L));
        TeachingClassForm f = new TeachingClassForm(2L, 1L, 1L, 30, 1, 1, 2, "1-16周", "A101", "选课中");
        TeachingClass updated = teachingClassService.update(10L, f);
        assertThat(updated.getCourseId()).isEqualTo(2L);
        verify(teachingClassMapper).updateById(any(TeachingClass.class));
    }

    // ---------- 删除保护 ----------

    @Test
    void deleteWithEnrollmentsThrows() {
        when(teachingClassMapper.selectById(10L)).thenReturn(teachingClass(10L, 1L, 1, 1, 2, 30));
        when(enrollmentMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> teachingClassService.delete(10L))
                .isInstanceOf(BizException.class).hasMessage("存在关联数据，无法删除");
        verify(teachingClassMapper, never()).deleteById(10L);
    }

    @Test
    void deleteWithoutEnrollmentsSucceeds() {
        when(teachingClassMapper.selectById(10L)).thenReturn(teachingClass(10L, 1L, 1, 1, 2, 30));
        when(enrollmentMapper.selectCount(any())).thenReturn(0L);
        teachingClassService.delete(10L);
        verify(teachingClassMapper).deleteById(10L);
    }

    // ---------- 分页 ----------

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void pageFiltersBySemesterAndEnriches() {
        Page<TeachingClass> page = new Page<>(1, 10);
        page.setRecords(List.of(teachingClass(10L, 1L, 1, 1, 2, 30)));
        page.setTotal(1);
        when(teachingClassMapper.selectPage(any(), any())).thenReturn(page);
        when(courseMapper.selectBatchIds(any())).thenReturn(List.of(course(1L, "PUBLIC_REQUIRED", 4L)));
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        teacher.setName("赵敏");
        when(teacherMapper.selectBatchIds(any())).thenReturn(List.of(teacher));
        Semester semester = new Semester();
        semester.setId(1L);
        semester.setName("2026-2027-1");
        when(semesterMapper.selectBatchIds(any())).thenReturn(List.of(semester));
        when(enrollmentMapper.selectCount(any())).thenReturn(3L);

        PageResult<TeachingClassView> result = teachingClassService.page(1, 10, 1L);
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.records().get(0).courseName()).isEqualTo("课程1");
        assertThat(result.records().get(0).teacherName()).isEqualTo("赵敏");
        assertThat(result.records().get(0).semesterName()).isEqualTo("2026-2027-1");
        assertThat(result.records().get(0).selectedCount()).isEqualTo(3L);

        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(teachingClassMapper).selectPage(any(), captor.capture());
        QueryWrapper wrapper = captor.getValue();
        assertThat(wrapper.getSqlSegment()).contains("semester_id");
        assertThat(wrapper.getParamNameValuePairs().containsValue(1L)).isTrue();
    }

    // ---------- 学生可选列表 ----------

    private void stubStudentDept4() {
        Student student = new Student();
        student.setId(4L);
        student.setClassId(4L);
        when(studentMapper.selectById(4L)).thenReturn(student);
        ClassInfo ci = new ClassInfo();
        ci.setId(4L);
        ci.setMajorId(4L);
        when(classInfoMapper.selectById(4L)).thenReturn(ci);
        Major major = new Major();
        major.setId(4L);
        major.setDepartmentId(4L);
        when(majorMapper.selectById(4L)).thenReturn(major);
    }

    @Test
    void availableWithoutCurrentSemesterReturnsEmpty() {
        when(semesterMapper.selectOne(any())).thenReturn(null);
        assertThat(teachingClassService.available(4L)).isEmpty();
    }

    @Test
    void availableComputesFlags() {
        Semester semester = new Semester();
        semester.setId(1L);
        semester.setName("2026-2027-1");
        semester.setIsCurrent(1);
        when(semesterMapper.selectOne(any())).thenReturn(semester);
        // tc10：公共课本院，day1 3-4（与我的 day1 1-2 相邻不冲突），容量充足
        // tc11：专业课他院，day1 2-3（与我的 day1 1-2 端点相等→冲突），满员
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(
                teachingClass(10L, 1L, 1, 3, 4, 30),
                teachingClass(11L, 2L, 1, 2, 3, 1)));
        Enrollment mine = new Enrollment();
        mine.setId(1L);
        mine.setStudentId(4L);
        mine.setTeachingClassId(12L);
        mine.setStatus("SELECTED");
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(mine));
        when(teachingClassMapper.selectBatchIds(any())).thenReturn(List.of(teachingClass(12L, 3L, 1, 1, 2, 30)));
        when(courseMapper.selectBatchIds(any())).thenReturn(List.of(
                course(1L, "PUBLIC_REQUIRED", 4L), course(2L, "MAJOR_REQUIRED", 5L)));
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        teacher.setName("赵敏");
        when(teacherMapper.selectBatchIds(any())).thenReturn(List.of(teacher));
        when(enrollmentMapper.selectCount(any())).thenReturn(0L, 1L);
        stubStudentDept4();

        List<AvailableClassView> views = teachingClassService.available(4L);
        assertThat(views).hasSize(2);
        AvailableClassView v10 = views.stream().filter(v -> v.id().equals(10L)).findFirst().orElseThrow();
        assertThat(v10.eligible()).isTrue();
        assertThat(v10.conflict()).isFalse();
        assertThat(v10.enrolled()).isFalse();
        assertThat(v10.full()).isFalse();
        assertThat(v10.selectedCount()).isEqualTo(0L);
        AvailableClassView v11 = views.stream().filter(v -> v.id().equals(11L)).findFirst().orElseThrow();
        assertThat(v11.eligible()).isFalse();
        assertThat(v11.conflict()).isTrue();
        assertThat(v11.full()).isTrue();
    }

    @Test
    void availableMarksEnrolledClass() {
        Semester semester = new Semester();
        semester.setId(1L);
        semester.setIsCurrent(1);
        when(semesterMapper.selectOne(any())).thenReturn(semester);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(teachingClass(10L, 1L, 1, 1, 2, 30)));
        Enrollment mine = new Enrollment();
        mine.setId(1L);
        mine.setStudentId(4L);
        mine.setTeachingClassId(10L);
        mine.setStatus("SELECTED");
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(mine));
        when(teachingClassMapper.selectBatchIds(any())).thenReturn(List.of(teachingClass(10L, 1L, 1, 1, 2, 30)));
        when(courseMapper.selectBatchIds(any())).thenReturn(List.of(course(1L, "PUBLIC_REQUIRED", 4L)));
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        teacher.setName("赵敏");
        when(teacherMapper.selectBatchIds(any())).thenReturn(List.of(teacher));
        when(enrollmentMapper.selectCount(any())).thenReturn(1L);
        stubStudentDept4();

        List<AvailableClassView> views = teachingClassService.available(4L);
        assertThat(views.get(0).enrolled()).isTrue();
        // 已选班自身不算冲突
        assertThat(views.get(0).conflict()).isFalse();
    }

    // ---------- 教师本人教学班（Task9 桥接 GET /api/teaching-classes/my） ----------

    @Test
    void myClassesReturnsOwnClassesWithNames() {
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        teacher.setName("赵敏");
        when(teacherMapper.selectOne(any())).thenReturn(teacher);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(teachingClass(10L, 1L, 1, 1, 2, 30)));
        when(courseMapper.selectBatchIds(any())).thenReturn(List.of(course(1L, "PUBLIC_REQUIRED", 4L)));
        when(teacherMapper.selectBatchIds(any())).thenReturn(List.of(teacher));
        Semester semester = new Semester();
        semester.setId(1L);
        semester.setName("2026-2027-1");
        when(semesterMapper.selectBatchIds(any())).thenReturn(List.of(semester));
        when(enrollmentMapper.selectCount(any())).thenReturn(2L);

        List<TeachingClassView> views = teachingClassService.myClasses(1L);
        assertThat(views).hasSize(1);
        assertThat(views.get(0).id()).isEqualTo(10L);
        assertThat(views.get(0).teacherId()).isEqualTo(1L);
        assertThat(views.get(0).courseName()).isEqualTo("课程1");
        assertThat(views.get(0).semesterName()).isEqualTo("2026-2027-1");
        assertThat(views.get(0).selectedCount()).isEqualTo(2L);
    }

    @Test
    void myClassesWithoutTeacherProfileThrows400() {
        when(teacherMapper.selectOne(any())).thenReturn(null);
        // lead 裁定：未绑定档案统一 400（原 403；业务前置条件而非授权失败）
        BizException ex = catchThrowableOfType(() -> teachingClassService.myClasses(99L), BizException.class);
        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex).hasMessage("当前账号未绑定教师档案");
        verify(teachingClassMapper, never()).selectList(any());
    }

    @Test
    void myClassesEmptyWhenNoClasses() {
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        when(teacherMapper.selectOne(any())).thenReturn(teacher);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of());
        assertThat(teachingClassService.myClasses(1L)).isEmpty();
    }
}
