package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.EnrollmentView;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * EnrollmentService 纯单元测试：mock Mapper，QueryWrapper 字符串列名，不依赖 TableInfo 缓存。
 * 覆盖选课规则顺序与中文文案、唯一约束复活、时间冲突区间（含端点相等/相邻不冲突）、
 * 归属链路、重修标记、退选窗口/成绩态/越权 403、并发 DuplicateKey 兜底。
 */
class EnrollmentServiceTest {

    private EnrollmentMapper enrollmentMapper;
    private TeachingClassMapper teachingClassMapper;
    private SemesterMapper semesterMapper;
    private CourseMapper courseMapper;
    private TeacherMapper teacherMapper;
    private StudentMapper studentMapper;
    private ClassInfoMapper classInfoMapper;
    private MajorMapper majorMapper;
    private GradeMapper gradeMapper;
    private EnrollmentService enrollmentService;

    @BeforeEach
    void setUp() {
        enrollmentMapper = mock(EnrollmentMapper.class);
        teachingClassMapper = mock(TeachingClassMapper.class);
        semesterMapper = mock(SemesterMapper.class);
        courseMapper = mock(CourseMapper.class);
        teacherMapper = mock(TeacherMapper.class);
        studentMapper = mock(StudentMapper.class);
        classInfoMapper = mock(ClassInfoMapper.class);
        majorMapper = mock(MajorMapper.class);
        gradeMapper = mock(GradeMapper.class);

        when(semesterMapper.selectById(1L)).thenReturn(openSemester());
        when(teachingClassMapper.selectById(10L)).thenReturn(teachingClass(10L, 1L, 1, 1, 2, 30));
        // Task12 并发硬化：select() 改走 FOR UPDATE 行锁读，单测桩同步委托到 selectById 保持行为一致
        when(teachingClassMapper.selectByIdForUpdate(10L)).thenAnswer(inv -> teachingClassMapper.selectById(10L));
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "PUBLIC_REQUIRED", 4L));
        when(enrollmentMapper.selectCount(any())).thenReturn(0L);
        when(enrollmentMapper.selectList(any())).thenReturn(List.of());
        when(enrollmentMapper.selectOne(any())).thenReturn(null);
        when(enrollmentMapper.countFailedPublished(any(), any())).thenReturn(0L);
        when(enrollmentMapper.insert(any(Enrollment.class))).thenAnswer(inv -> {
            inv.getArgument(0, Enrollment.class).setId(100L);
            return 1;
        });
        enrollmentService = new EnrollmentService(enrollmentMapper, teachingClassMapper, semesterMapper,
                courseMapper, teacherMapper, studentMapper, classInfoMapper, majorMapper, gradeMapper);
    }

    private Semester openSemester() {
        Semester s = new Semester();
        s.setId(1L);
        s.setName("2026-2027-1");
        s.setIsCurrent(1);
        s.setSelectionStart(LocalDateTime.now().minusDays(1));
        s.setSelectionEnd(LocalDateTime.now().plusDays(1));
        return s;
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

    private Course course(Long id, String category, Long departmentId) {
        Course c = new Course();
        c.setId(id);
        c.setCode("C" + id);
        c.setName("课程" + id);
        c.setCategory(category);
        c.setDepartmentId(departmentId);
        return c;
    }

    private Enrollment enrollment(Long id, Long studentId, Long teachingClassId, String status) {
        Enrollment e = new Enrollment();
        e.setId(id);
        e.setStudentId(studentId);
        e.setTeachingClassId(teachingClassId);
        e.setStatus(status);
        e.setIsRetake(0);
        return e;
    }

    /** 学生 4 → 班级 4 → 专业 4 → 学院 4。 */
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

    // ---------- 规则① 选课窗口 ----------

    @Test
    void selectAfterWindowEndThrows() {
        Semester s = openSemester();
        s.setSelectionStart(LocalDateTime.now().minusDays(10));
        s.setSelectionEnd(LocalDateTime.now().minusDays(1));
        when(semesterMapper.selectById(1L)).thenReturn(s);
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("不在选课时间窗口内");
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    @Test
    void selectBeforeWindowStartThrows() {
        Semester s = openSemester();
        s.setSelectionStart(LocalDateTime.now().plusDays(1));
        s.setSelectionEnd(LocalDateTime.now().plusDays(10));
        when(semesterMapper.selectById(1L)).thenReturn(s);
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("不在选课时间窗口内");
    }

    @Test
    void selectNonCurrentSemesterThrows() {
        Semester s = openSemester();
        s.setIsCurrent(0);
        when(semesterMapper.selectById(1L)).thenReturn(s);
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("不在选课时间窗口内");
    }

    @Test
    void selectWithNullWindowThrows() {
        Semester s = openSemester();
        s.setSelectionStart(null);
        s.setSelectionEnd(null);
        when(semesterMapper.selectById(1L)).thenReturn(s);
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("不在选课时间窗口内");
    }

    @Test
    void windowRulePrecedesCapacityRule() {
        Semester s = openSemester();
        s.setSelectionEnd(LocalDateTime.now().minusDays(1));
        when(semesterMapper.selectById(1L)).thenReturn(s);
        when(enrollmentMapper.selectCount(any())).thenReturn(99L);
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("不在选课时间窗口内");
        verify(enrollmentMapper, never()).selectCount(any());
    }

    // ---------- 规则② 容量 ----------

    @Test
    void selectFullClassThrows() {
        when(enrollmentMapper.selectCount(any())).thenReturn(30L);
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("容量已满");
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    @Test
    void capacityRulePrecedesDuplicateRule() {
        // 规则顺序②先于④：满员时即使本人已选也报容量已满
        when(enrollmentMapper.selectCount(any())).thenReturn(30L);
        Enrollment existing = enrollment(1L, 4L, 10L, "SELECTED");
        when(enrollmentMapper.selectOne(any())).thenReturn(existing);
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("容量已满");
    }

    // ---------- 规则③ 时间冲突 ----------

    @Test
    void selectOverlappingSectionsThrows() {
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(enrollment(1L, 4L, 11L, "SELECTED")));
        when(teachingClassMapper.selectBatchIds(any())).thenReturn(List.of(teachingClass(11L, 2L, 1, 2, 3, 30)));
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("上课时间冲突");
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    @Test
    void selectEndpointEqualityConflicts() {
        // 目标 1-2 节与已选 2-3 节在端点 2 相等 → 冲突
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(enrollment(1L, 4L, 11L, "SELECTED")));
        when(teachingClassMapper.selectBatchIds(any())).thenReturn(List.of(teachingClass(11L, 2L, 1, 2, 3, 30)));
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("上课时间冲突");
    }

    @Test
    void selectAdjacentSectionsDoesNotConflict() {
        // 目标 1-2 节与已选 3-4 节相邻 → 不冲突
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(enrollment(1L, 4L, 11L, "SELECTED")));
        when(teachingClassMapper.selectBatchIds(any())).thenReturn(List.of(teachingClass(11L, 2L, 1, 3, 4, 30)));
        Enrollment created = enrollmentService.select(4L, 10L);
        assertThat(created.getId()).isEqualTo(100L);
        verify(enrollmentMapper).insert(any(Enrollment.class));
    }

    @Test
    void selectDifferentDayDoesNotConflict() {
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(enrollment(1L, 4L, 11L, "SELECTED")));
        when(teachingClassMapper.selectBatchIds(any())).thenReturn(List.of(teachingClass(11L, 2L, 2, 1, 2, 30)));
        enrollmentService.select(4L, 10L);
        verify(enrollmentMapper).insert(any(Enrollment.class));
    }

    @Test
    void withdrawnEnrollmentDoesNotCauseConflict() {
        // 已退选记录不参与冲突比对（selectList 只查 SELECTED，此处模拟返回空）
        when(enrollmentMapper.selectList(any())).thenReturn(List.of());
        enrollmentService.select(4L, 10L);
        verify(enrollmentMapper).insert(any(Enrollment.class));
    }

    // ---------- 规则④ 重复 ----------

    @Test
    void selectAlreadySelectedThrows() {
        Enrollment existing = enrollment(1L, 4L, 10L, "SELECTED");
        when(enrollmentMapper.selectOne(any())).thenReturn(existing);
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(existing));
        when(teachingClassMapper.selectBatchIds(any())).thenReturn(List.of(teachingClass(10L, 1L, 1, 1, 2, 30)));
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("已选过该教学班");
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    // ---------- 规则⑤ 归属 ----------

    @Test
    void selectPublicCourseAllowsAnyDepartment() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "PUBLIC_ELECTIVE", 4L));
        stubStudentDept4();
        Enrollment created = enrollmentService.select(4L, 10L);
        assertThat(created.getStatus()).isEqualTo("SELECTED");
        verify(enrollmentMapper).insert(any(Enrollment.class));
    }

    @Test
    void selectMajorCourseFromOtherDepartmentThrows() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "MAJOR_REQUIRED", 5L));
        stubStudentDept4();
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("该课程仅限开课学院学生选修");
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    @Test
    void selectMajorElectiveFromOtherDepartmentThrows() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "MAJOR_ELECTIVE", 5L));
        stubStudentDept4();
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("该课程仅限开课学院学生选修");
    }

    @Test
    void selectMajorCourseFromSameDepartmentSucceeds() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "MAJOR_REQUIRED", 4L));
        stubStudentDept4();
        enrollmentService.select(4L, 10L);
        verify(enrollmentMapper).insert(any(Enrollment.class));
    }

    // ---------- 规则⑥ 重修标记 ----------

    @Test
    void selectWithFailedPublishedGradeMarksRetake() {
        when(enrollmentMapper.countFailedPublished(4L, 1L)).thenReturn(1L);
        Enrollment created = enrollmentService.select(4L, 10L);
        assertThat(created.getIsRetake()).isEqualTo(1);
    }

    @Test
    void selectWithoutFailedGradeNotRetake() {
        when(enrollmentMapper.countFailedPublished(4L, 1L)).thenReturn(0L);
        Enrollment created = enrollmentService.select(4L, 10L);
        assertThat(created.getIsRetake()).isEqualTo(0);
    }

    // ---------- 唯一约束复活与并发兜底 ----------

    @Test
    void selectAfterWithdrawRevivesSameRecord() {
        Enrollment withdrawn = enrollment(1L, 4L, 10L, "WITHDRAWN");
        when(enrollmentMapper.selectOne(any())).thenReturn(withdrawn);
        when(enrollmentMapper.countFailedPublished(4L, 1L)).thenReturn(1L);
        Enrollment result = enrollmentService.select(4L, 10L);
        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getStatus()).isEqualTo("SELECTED");
        assertThat(result.getIsRetake()).isEqualTo(1);
        verify(enrollmentMapper).updateById(withdrawn);
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    @Test
    void duplicateKeyWithExistingRecordMapsToDuplicateMessage() {
        Enrollment existing = enrollment(1L, 4L, 10L, "SELECTED");
        when(enrollmentMapper.selectOne(any())).thenReturn(null, existing);
        when(enrollmentMapper.insert(any(Enrollment.class))).thenThrow(new DuplicateKeyException("uk_enrollment_student_class"));
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("已选过该教学班");
    }

    @Test
    void duplicateKeyWithoutRecordMapsToCapacityMessage() {
        when(enrollmentMapper.selectOne(any())).thenReturn(null);
        when(enrollmentMapper.insert(any(Enrollment.class))).thenThrow(new DuplicateKeyException("uk_enrollment_student_class"));
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessage("容量已满");
    }

    @Test
    void selectMissingTeachingClassThrows() {
        when(teachingClassMapper.selectById(99L)).thenReturn(null);
        assertThatThrownBy(() -> enrollmentService.select(4L, 99L))
                .isInstanceOf(BizException.class)
                .hasMessage("教学班不存在");
    }

    // ---------- 退选 ----------

    private Enrollment stubWithdrawContext(String gradeStatus) {
        Enrollment e = enrollment(1L, 4L, 10L, "SELECTED");
        when(enrollmentMapper.selectById(1L)).thenReturn(e);
        when(enrollmentMapper.findGradeStatus(1L)).thenReturn(gradeStatus);
        return e;
    }

    @Test
    void withdrawWithoutGradeSucceeds() {
        Enrollment e = stubWithdrawContext(null);
        enrollmentService.withdraw(4L, 1L);
        assertThat(e.getStatus()).isEqualTo("WITHDRAWN");
        verify(enrollmentMapper).updateById(e);
    }

    @Test
    void withdrawWithDraftGradeSucceeds() {
        Enrollment e = stubWithdrawContext("DRAFT");
        enrollmentService.withdraw(4L, 1L);
        assertThat(e.getStatus()).isEqualTo("WITHDRAWN");
    }

    @Test
    void withdrawWithSubmittedGradeThrows() {
        stubWithdrawContext("SUBMITTED");
        assertThatThrownBy(() -> enrollmentService.withdraw(4L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessage("成绩已提交，不可退选");
        verify(enrollmentMapper, never()).updateById(any(Enrollment.class));
    }

    @Test
    void withdrawWithPublishedGradeThrows() {
        stubWithdrawContext("PUBLISHED");
        assertThatThrownBy(() -> enrollmentService.withdraw(4L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessage("成绩已提交，不可退选");
    }

    @Test
    void withdrawOutsideWindowThrows() {
        stubWithdrawContext(null);
        Semester s = openSemester();
        s.setSelectionEnd(LocalDateTime.now().minusDays(1));
        when(semesterMapper.selectById(1L)).thenReturn(s);
        assertThatThrownBy(() -> enrollmentService.withdraw(4L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessage("不在选课时间窗口内");
        verify(enrollmentMapper, never()).updateById(any(Enrollment.class));
    }

    @Test
    void withdrawOthersRecordReturns403() {
        Enrollment e = enrollment(1L, 999L, 10L, "SELECTED");
        when(enrollmentMapper.selectById(1L)).thenReturn(e);
        assertThatThrownBy(() -> enrollmentService.withdraw(4L, 1L))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.getCode()).isEqualTo(403));
        verify(enrollmentMapper, never()).updateById(any(Enrollment.class));
    }

    @Test
    void withdrawAlreadyWithdrawnThrows() {
        Enrollment e = enrollment(1L, 4L, 10L, "WITHDRAWN");
        when(enrollmentMapper.selectById(1L)).thenReturn(e);
        assertThatThrownBy(() -> enrollmentService.withdraw(4L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessage("该选课已退选");
    }

    @Test
    void withdrawMissingRecordThrows() {
        when(enrollmentMapper.selectById(99L)).thenReturn(null);
        assertThatThrownBy(() -> enrollmentService.withdraw(4L, 99L))
                .isInstanceOf(BizException.class)
                .hasMessage("选课记录不存在");
    }

    // ---------- 我的选课 / 课表 / 管理分页 ----------

    private void stubViewLookups() {
        Student student = new Student();
        student.setId(4L);
        student.setStudentNo("2023010102");
        student.setName("张伟");
        when(studentMapper.selectBatchIds(any())).thenReturn(List.of(student));
        when(teachingClassMapper.selectBatchIds(any())).thenReturn(List.of(teachingClass(10L, 1L, 1, 1, 2, 30)));
        when(courseMapper.selectBatchIds(any())).thenReturn(List.of(course(1L, "PUBLIC_REQUIRED", 4L)));
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        teacher.setName("赵敏");
        when(teacherMapper.selectBatchIds(any())).thenReturn(List.of(teacher));
        when(semesterMapper.selectBatchIds(any())).thenReturn(List.of(openSemester()));
    }

    @Test
    void myEnrollmentsReturnsEnrichedViews() {
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(enrollment(1L, 4L, 10L, "SELECTED")));
        stubViewLookups();
        List<EnrollmentView> views = enrollmentService.myEnrollments(4L);
        assertThat(views).hasSize(1);
        assertThat(views.get(0).studentNo()).isEqualTo("2023010102");
        assertThat(views.get(0).courseName()).isEqualTo("课程1");
        assertThat(views.get(0).teacherName()).isEqualTo("赵敏");
        assertThat(views.get(0).dayOfWeek()).isEqualTo(1);
    }

    @Test
    void scheduleReturnsCurrentSemesterGridItems() {
        when(semesterMapper.selectOne(any())).thenReturn(openSemester());
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(enrollment(1L, 4L, 10L, "SELECTED")));
        stubViewLookups();
        ScheduleView view = enrollmentService.schedule(4L);
        assertThat(view.semesterName()).isEqualTo("2026-2027-1");
        assertThat(view.items()).hasSize(1);
        assertThat(view.items().get(0).courseName()).isEqualTo("课程1");
        assertThat(view.items().get(0).startSection()).isEqualTo(1);
        assertThat(view.items().get(0).endSection()).isEqualTo(2);
    }

    @Test
    void scheduleWithoutCurrentSemesterReturnsEmpty() {
        when(semesterMapper.selectOne(any())).thenReturn(null);
        ScheduleView view = enrollmentService.schedule(4L);
        assertThat(view.items()).isEmpty();
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void adminPageFiltersByStudentId() {
        Page<Enrollment> page = new Page<>(1, 10);
        page.setRecords(List.of());
        page.setTotal(0);
        when(enrollmentMapper.selectPage(any(), any())).thenReturn(page);
        enrollmentService.pageForUser(1, 10, null, 4L, new LoginUser(1L, "admin", "ADMIN"));
        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(enrollmentMapper).selectPage(any(), captor.capture());
        QueryWrapper wrapper = captor.getValue();
        // MP 3.5.19 惰性渲染：先触发 getSqlSegment 再断言参数
        assertThat(wrapper.getSqlSegment()).contains("student_id");
        assertThat(wrapper.getParamNameValuePairs().containsValue(4L)).isTrue();
    }

    @Test
    void teacherCannotPageOthersTeachingClass() {
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        when(teacherMapper.selectOne(any())).thenReturn(teacher);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(teachingClass(10L, 1L, 1, 1, 2, 30)));
        assertThatThrownBy(() -> enrollmentService.pageForUser(1, 10, 99L, null, new LoginUser(13L, "T002", "TEACHER")))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.getCode()).isEqualTo(403));
    }

    @Test
    void teacherPageUnboundProfileThrows400() {
        when(teacherMapper.selectOne(any())).thenReturn(null);
        // lead 裁定：未绑定档案统一 400（业务前置条件而非授权失败）
        assertThatThrownBy(() -> enrollmentService.pageForUser(1, 10, null, null, new LoginUser(13L, "T002", "TEACHER")))
                .isInstanceOfSatisfying(BizException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo(400);
                    assertThat(ex).hasMessage("当前账号未绑定教师档案");
                });
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void teacherPageWithoutFilterRestrictsToOwnClasses() {
        Teacher teacher = new Teacher();
        teacher.setId(1L);
        when(teacherMapper.selectOne(any())).thenReturn(teacher);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(teachingClass(10L, 1L, 1, 1, 2, 30)));
        Page<Enrollment> page = new Page<>(1, 10);
        page.setRecords(List.of());
        page.setTotal(0);
        when(enrollmentMapper.selectPage(any(), any())).thenReturn(page);
        enrollmentService.pageForUser(1, 10, null, null, new LoginUser(13L, "T002", "TEACHER"));
        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(enrollmentMapper).selectPage(any(), captor.capture());
        QueryWrapper wrapper = captor.getValue();
        assertThat(wrapper.getSqlSegment()).contains("teaching_class_id");
        assertThat(wrapper.getParamNameValuePairs().containsValue(10L)).isTrue();
    }

    @Test
    void crossSemesterOverlapDoesNotConflict() {
        // 仅同学期判冲突：另一学期同天同节次重叠不应阻止选课（reviewer Minor-3 补覆盖）
        TeachingClass other = teachingClass(20L, 1L, 1, 1, 2, 30);
        other.setSemesterId(2L);
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(enrollment(50L, 4L, 20L, "SELECTED")));
        when(teachingClassMapper.selectBatchIds(any())).thenReturn(List.of(other));
        Enrollment result = enrollmentService.select(4L, 10L);
        assertThat(result.getTeachingClassId()).isEqualTo(10L);
        verify(enrollmentMapper).insert(any(Enrollment.class));
    }

    @Test
    void majorCourseWithBrokenDeptChainRejected() {
        // 归属链路缺失（专业未挂学院）→ 专业课拒绝（reviewer Minor-3 补覆盖）
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "MAJOR_REQUIRED", 4L));
        stubStudentDept4();
        Major major = new Major();
        major.setId(4L);
        major.setDepartmentId(null);
        when(majorMapper.selectById(4L)).thenReturn(major);
        assertThatThrownBy(() -> enrollmentService.select(4L, 10L))
                .isInstanceOf(BizException.class).hasMessage("该课程仅限开课学院学生选修");
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    // ---------- Task8：成绩随选课自动创建 / 退选删除 DRAFT ----------

    @Test
    void selectCreatesDraftGrade() {
        Enrollment result = enrollmentService.select(4L, 10L);
        ArgumentCaptor<Grade> captor = ArgumentCaptor.forClass(Grade.class);
        verify(gradeMapper).insert(captor.capture());
        Grade g = captor.getValue();
        assertThat(g.getEnrollmentId()).isEqualTo(result.getId());
        assertThat(g.getStatus()).isEqualTo("DRAFT");
        assertThat(g.getUsualScore()).isNull();
        assertThat(g.getExperimentScore()).isNull();
        assertThat(g.getFinalScore()).isNull();
        assertThat(g.getTotalScore()).isNull();
        assertThat(g.getGradePoint()).isNull();
        assertThat(g.getMakeupScore()).isNull();
        assertThat(g.getIsMakeupPassed()).isNull();
    }

    @Test
    void selectRevivalCreatesGradeWhenMissing() {
        Enrollment withdrawn = enrollment(100L, 4L, 10L, "WITHDRAWN");
        when(enrollmentMapper.selectOne(any())).thenReturn(withdrawn);
        when(gradeMapper.selectOne(any())).thenReturn(null);
        enrollmentService.select(4L, 10L);
        verify(enrollmentMapper).updateById(withdrawn);
        ArgumentCaptor<Grade> captor = ArgumentCaptor.forClass(Grade.class);
        verify(gradeMapper).insert(captor.capture());
        assertThat(captor.getValue().getEnrollmentId()).isEqualTo(100L);
        assertThat(captor.getValue().getStatus()).isEqualTo("DRAFT");
    }

    @Test
    void selectRevivalKeepsExistingGrade() {
        Enrollment withdrawn = enrollment(100L, 4L, 10L, "WITHDRAWN");
        when(enrollmentMapper.selectOne(any())).thenReturn(withdrawn);
        Grade existing = new Grade();
        existing.setId(500L);
        existing.setEnrollmentId(100L);
        existing.setStatus("DRAFT");
        when(gradeMapper.selectOne(any())).thenReturn(existing);
        enrollmentService.select(4L, 10L);
        verify(gradeMapper, never()).insert(any(Grade.class));
    }

    @Test
    void selectRevivalDuplicateInsertIsIdempotent() {
        // 修复轮2 Minor#3：RR 下同事务重查恒 null，唯一键冲突本身即证明成绩已存在 → catch 后直接返回（不重查）
        Enrollment withdrawn = enrollment(100L, 4L, 10L, "WITHDRAWN");
        when(enrollmentMapper.selectOne(any())).thenReturn(withdrawn);
        when(gradeMapper.selectOne(any())).thenReturn(null); // 仅一次初查；RR 快照下重查也必然 null
        when(gradeMapper.insert(any(Grade.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry for key 'uk_grade_enrollment'"));
        Enrollment result = enrollmentService.select(4L, 10L);
        assertThat(result.getStatus()).isEqualTo("SELECTED");
        verify(gradeMapper, times(1)).insert(any(Grade.class));
        verify(gradeMapper, times(1)).selectOne(any()); // 不再重查
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void withdrawDeletesDraftGrade() {
        Enrollment e = enrollment(100L, 4L, 10L, "SELECTED");
        when(enrollmentMapper.selectById(100L)).thenReturn(e);
        when(enrollmentMapper.findGradeStatus(100L)).thenReturn("DRAFT");
        enrollmentService.withdraw(4L, 100L);
        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(gradeMapper).delete(captor.capture());
        QueryWrapper wrapper = captor.getValue();
        wrapper.getSqlSegment();
        assertThat(wrapper.getSqlSegment()).contains("enrollment_id");
        assertThat(wrapper.getParamNameValuePairs().containsValue(100L)).isTrue();
        assertThat(e.getStatus()).isEqualTo("WITHDRAWN");
    }
}
