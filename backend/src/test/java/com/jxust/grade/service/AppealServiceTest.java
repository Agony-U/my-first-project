package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** AppealService 纯单元测试：异议三态、每成绩限1条、教师归属、教务联动改分顺序。 */
class AppealServiceTest {

    private GradeAppealMapper gradeAppealMapper;
    private GradeMapper gradeMapper;
    private EnrollmentMapper enrollmentMapper;
    private TeachingClassMapper teachingClassMapper;
    private TeacherMapper teacherMapper;
    private StudentMapper studentMapper;
    private SysUserMapper sysUserMapper;
    private CourseMapper courseMapper;
    private GradeService gradeService;
    private AppealService service;

    private Student student;
    private Teacher teacher;
    private SysUser admin;
    private TeachingClass tc;
    private Enrollment enrollment;
    private Grade grade;
    private GradeAppeal appeal;

    @BeforeEach
    void setUp() {
        gradeAppealMapper = mock(GradeAppealMapper.class);
        gradeMapper = mock(GradeMapper.class);
        enrollmentMapper = mock(EnrollmentMapper.class);
        teachingClassMapper = mock(TeachingClassMapper.class);
        teacherMapper = mock(TeacherMapper.class);
        studentMapper = mock(StudentMapper.class);
        sysUserMapper = mock(SysUserMapper.class);
        courseMapper = mock(CourseMapper.class);
        gradeService = mock(GradeService.class);
        service = new AppealService(gradeAppealMapper, gradeMapper, enrollmentMapper,
                teachingClassMapper, teacherMapper, studentMapper, sysUserMapper, courseMapper, gradeService);

        student = new Student();
        student.setId(4L);
        student.setUserId(3L);
        student.setStudentNo("2023010101");
        student.setName("张伟");

        teacher = new Teacher();
        teacher.setId(1L);
        teacher.setUserId(13L);

        admin = new SysUser();
        admin.setId(1L);
        admin.setRole("ADMIN");

        tc = new TeachingClass();
        tc.setId(21L);
        tc.setTeacherId(1L);
        tc.setCourseId(15L);

        enrollment = new Enrollment();
        enrollment.setId(9L);
        enrollment.setStudentId(4L);
        enrollment.setTeachingClassId(21L);

        grade = new Grade();
        grade.setId(100L);
        grade.setEnrollmentId(9L);
        grade.setStatus("PUBLISHED");
        grade.setTotalScore(new BigDecimal("80.0"));

        appeal = new GradeAppeal();
        appeal.setId(200L);
        appeal.setGradeId(100L);
        appeal.setStudentId(4L);
        appeal.setReason("期末分数核错");
        appeal.setStatus("PENDING");

        when(studentMapper.selectOne(any())).thenReturn(student);
        when(teacherMapper.selectOne(any())).thenReturn(teacher);
        when(sysUserMapper.selectById(1L)).thenReturn(admin);
        when(gradeMapper.selectById(100L)).thenReturn(grade);
        when(enrollmentMapper.selectById(9L)).thenReturn(enrollment);
        when(teachingClassMapper.selectById(21L)).thenReturn(tc);
        when(gradeAppealMapper.selectById(200L)).thenReturn(appeal);
        when(gradeAppealMapper.selectByIdForUpdate(200L)).thenReturn(appeal);
    }

    private static BizException biz(Runnable action) {
        try {
            action.run();
            fail("应当抛出 BizException");
            return null;
        } catch (BizException e) {
            return e;
        }
    }

    // ---------- create ----------

    @Test
    void createInsertsPendingAppeal() {
        when(gradeAppealMapper.selectOne(any())).thenReturn(null);
        service.create(3L, 100L, "期末分数核错");
        ArgumentCaptor<GradeAppeal> captor = ArgumentCaptor.forClass(GradeAppeal.class);
        verify(gradeAppealMapper).insert(captor.capture());
        GradeAppeal saved = captor.getValue();
        assertEquals(100L, saved.getGradeId());
        assertEquals(4L, saved.getStudentId());
        assertEquals("期末分数核错", saved.getReason());
        assertEquals("PENDING", saved.getStatus());
        assertNotNull(saved.getCreatedAt());
    }

    @Test
    void createRejectsDuplicatePerGrade() {
        when(gradeAppealMapper.selectOne(any())).thenReturn(appeal);
        assertEquals("已提交过异议", biz(() -> service.create(3L, 100L, "再提一次")).getMessage());
        verify(gradeAppealMapper, never()).insert(any(GradeAppeal.class));
    }

    @Test
    void createRejectsOtherStudentsGrade() {
        enrollment.setStudentId(5L);
        BizException e = biz(() -> service.create(3L, 100L, "理由"));
        assertEquals(403, e.getCode());
        assertEquals("无权操作他人成绩", e.getMessage());
    }

    @Test
    void createRejectsNonPublishedGrade() {
        grade.setStatus("DRAFT");
        assertEquals("仅已发布成绩可提出异议", biz(() -> service.create(3L, 100L, "理由")).getMessage());
    }

    @Test
    void createRejectsBlankReason() {
        assertEquals("异议理由不能为空", biz(() -> service.create(3L, 100L, " ")).getMessage());
    }

    @Test
    void createRejectsMissingStudentProfile() {
        when(studentMapper.selectOne(any())).thenReturn(null);
        BizException e = biz(() -> service.create(3L, 100L, "理由"));
        assertEquals(400, e.getCode());
        assertEquals("当前账号未绑定学生档案", e.getMessage());
    }

    // ---------- lead 裁定：未绑定档案统一 400（已认证+角色正确仅缺档案=业务前置条件，非授权失败） ----------

    @Test
    void pageForUserStudentUnboundThrows400() {
        when(studentMapper.selectOne(any())).thenReturn(null);
        LoginUser user = new LoginUser(3L, "2023010101", "STUDENT");
        BizException e = biz(() -> service.pageForUser(user, null, 1, 10));
        assertEquals(400, e.getCode());
        assertEquals("当前账号未绑定学生档案", e.getMessage());
    }

    @Test
    void pageForUserTeacherUnboundThrows400() {
        when(teacherMapper.selectOne(any())).thenReturn(null);
        LoginUser user = new LoginUser(13L, "T002", "TEACHER");
        BizException e = biz(() -> service.pageForUser(user, null, 1, 10));
        assertEquals(400, e.getCode());
        assertEquals("当前账号未绑定教师档案", e.getMessage());
    }

    @Test
    void teacherHandleUnboundTeacherThrows400() {
        when(teacherMapper.selectOne(any())).thenReturn(null);
        BizException e = biz(() -> service.teacherHandle(13L, 200L, true, "核分无误"));
        assertEquals(400, e.getCode());
        assertEquals("当前账号未绑定教师档案", e.getMessage());
    }

    @Test
    void createRejectsMissingGrade() {
        when(gradeMapper.selectById(100L)).thenReturn(null);
        assertEquals("成绩不存在", biz(() -> service.create(3L, 100L, "理由")).getMessage());
    }

    @Test
    void createDuplicateKeyFallback() {
        when(gradeAppealMapper.selectOne(any())).thenReturn(null);
        when(gradeAppealMapper.insert(any(GradeAppeal.class))).thenThrow(new DuplicateKeyException("dup"));
        assertEquals("已提交过异议", biz(() -> service.create(3L, 100L, "理由")).getMessage());
    }

    // ---------- teacherHandle ----------

    @Test
    void teacherRejectRequiresReply() {
        assertEquals("驳回必须填写答复", biz(() -> service.teacherHandle(13L, 200L, true, " ")).getMessage());
        verify(gradeAppealMapper, never()).updateById(any(GradeAppeal.class));
    }

    @Test
    void teacherRejectSetsRejected() {
        service.teacherHandle(13L, 200L, true, "核分无误");
        ArgumentCaptor<GradeAppeal> captor = ArgumentCaptor.forClass(GradeAppeal.class);
        verify(gradeAppealMapper).updateById(captor.capture());
        GradeAppeal saved = captor.getValue();
        assertEquals("REJECTED", saved.getStatus());
        assertEquals("核分无误", saved.getReply());
        assertEquals(13L, saved.getHandlerId());
        assertNotNull(saved.getHandledAt());
        verify(gradeAppealMapper).selectByIdForUpdate(200L);
    }

    @Test
    void teacherEndorseKeepsPending() {
        service.teacherHandle(13L, 200L, false, "卷面确有误");
        ArgumentCaptor<GradeAppeal> captor = ArgumentCaptor.forClass(GradeAppeal.class);
        verify(gradeAppealMapper).updateById(captor.capture());
        GradeAppeal saved = captor.getValue();
        assertEquals("PENDING", saved.getStatus());
        assertEquals("卷面确有误", saved.getTeacherOpinion());
        assertNull(saved.getHandlerId());
        assertNull(saved.getHandledAt());
    }

    @Test
    void teacherEndorseRequiresOpinion() {
        assertEquals("教师意见不能为空", biz(() -> service.teacherHandle(13L, 200L, false, " ")).getMessage());
    }

    @Test
    void teacherCannotHandleAfterEndorsingToAdmin() {
        service.teacherHandle(13L, 200L, false, "卷面确有误");
        BizException e = biz(() -> service.teacherHandle(13L, 200L, true, "已改口"));
        assertEquals("教师已认可并转教务，不能重复处理", e.getMessage());
    }

    @Test
    void teacherRejectsOtherTeachersClass() {
        tc.setTeacherId(2L);
        BizException e = biz(() -> service.teacherHandle(13L, 200L, true, "核分无误"));
        assertEquals(403, e.getCode());
        assertEquals("无权处理他人教学班的异议", e.getMessage());
    }

    @Test
    void teacherRejectsAlreadyHandled() {
        appeal.setStatus("REJECTED");
        assertEquals("异议已处理", biz(() -> service.teacherHandle(13L, 200L, true, "核分无误")).getMessage());
    }

    // ---------- adminHandle ----------

    @Test
    void adminAcceptChangesGradeThenAccepted() {
        ScoreInput input = new ScoreInput(new BigDecimal("85"), new BigDecimal("80"), new BigDecimal("80"));
        when(gradeService.changePublished(eq(1L), eq(100L), any(ScoreInput.class), eq("异议成立，更正分数"))).thenReturn(grade);
        service.adminHandle(1L, 200L, true, "异议成立，更正分数", input);
        InOrder order = inOrder(gradeService, gradeAppealMapper);
        order.verify(gradeService).changePublished(1L, 100L, input, "异议成立，更正分数");
        ArgumentCaptor<GradeAppeal> captor = ArgumentCaptor.forClass(GradeAppeal.class);
        order.verify(gradeAppealMapper).updateById(captor.capture());
        GradeAppeal saved = captor.getValue();
        assertEquals("ACCEPTED", saved.getStatus());
        assertEquals("异议成立，更正分数", saved.getReply());
        assertEquals(1L, saved.getHandlerId());
        assertNotNull(saved.getHandledAt());
        verify(gradeAppealMapper).selectByIdForUpdate(200L);
    }

    @Test
    void adminAcceptRequiresNewScores() {
        assertEquals("认可异议必须提供改分分数", biz(() -> service.adminHandle(1L, 200L, true, "答复", null)).getMessage());
        verify(gradeService, never()).changePublished(any(), any(), any(), any());
    }

    @Test
    void adminAcceptRequiresReply() {
        ScoreInput input = new ScoreInput(new BigDecimal("85"), new BigDecimal("80"), new BigDecimal("80"));
        assertEquals("处理答复不能为空", biz(() -> service.adminHandle(1L, 200L, true, " ", input)).getMessage());
        verify(gradeService, never()).changePublished(any(), any(), any(), any());
    }

    @Test
    void adminRejectRequiresReply() {
        assertEquals("驳回必须填写答复", biz(() -> service.adminHandle(1L, 200L, false, null, null)).getMessage());
    }

    @Test
    void adminRejectSetsRejectedWithoutChange() {
        service.adminHandle(1L, 200L, false, "复核无误", null);
        ArgumentCaptor<GradeAppeal> captor = ArgumentCaptor.forClass(GradeAppeal.class);
        verify(gradeAppealMapper).updateById(captor.capture());
        GradeAppeal saved = captor.getValue();
        assertEquals("REJECTED", saved.getStatus());
        assertEquals("复核无误", saved.getReply());
        assertEquals(1L, saved.getHandlerId());
        assertNotNull(saved.getHandledAt());
        verify(gradeService, never()).changePublished(any(), any(), any(), any());
    }

    @Test
    void adminHandleRejectsNonAdmin() {
        SysUser notAdmin = new SysUser();
        notAdmin.setId(1L);
        notAdmin.setRole("TEACHER");
        when(sysUserMapper.selectById(1L)).thenReturn(notAdmin);
        BizException e = biz(() -> service.adminHandle(1L, 200L, false, "复核无误", null));
        assertEquals(403, e.getCode());
        assertEquals("无权限访问", e.getMessage());
    }

    @Test
    void adminRejectsAlreadyHandled() {
        appeal.setStatus("ACCEPTED");
        assertEquals("异议已处理", biz(() -> service.adminHandle(1L, 200L, false, "复核无误", null)).getMessage());
    }

    // ---------- pageForUser ----------

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void studentPageScopedToOwnAppeals() {
        Page<GradeAppeal> empty = new Page<>(1, 10);
        empty.setRecords(List.of());
        when(gradeAppealMapper.selectPage(any(), any())).thenReturn(empty);
        var result = service.pageForUser(new LoginUser(3L, "2023010101", "STUDENT"), null, 1, 10);
        assertTrue(result.records().isEmpty());
        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(gradeAppealMapper).selectPage(any(), captor.capture());
        QueryWrapper wrapper = captor.getValue();
        wrapper.getSqlSegment();
        assertTrue(wrapper.getSqlSegment().contains("student_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(4L));
    }

    @Test
    void teacherWithNoClassesGetsEmptyPage() {
        when(teachingClassMapper.selectList(any())).thenReturn(List.of());
        var result = service.pageForUser(new LoginUser(13L, "T002", "TEACHER"), null, 1, 10);
        assertTrue(result.records().isEmpty());
        assertEquals(0L, result.total());
        verify(gradeAppealMapper, never()).selectPage(any(), any());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void appealViewCarriesCourseAndScoreContextForGrading() {
        Page<GradeAppeal> records = new Page<>(1, 10);
        records.setTotal(1);
        records.setRecords(List.of(appeal));
        when(gradeAppealMapper.selectPage(any(), any())).thenReturn(records);
        when(studentMapper.selectList(any())).thenReturn(List.of(student));
        grade.setUsualScore(new BigDecimal("82.5"));
        grade.setExperimentScore(new BigDecimal("76.0"));
        grade.setFinalScore(new BigDecimal("80.0"));
        when(gradeMapper.selectList(any())).thenReturn(List.of(grade));
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(enrollment));
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(tc));
        Course course = new Course();
        course.setId(15L);
        course.setName("数据结构");
        course.setUsualWeight(30);
        course.setExperimentWeight(10);
        course.setFinalWeight(60);
        when(courseMapper.selectList(any())).thenReturn(List.of(course));

        var result = service.pageForUser(new LoginUser(1L, "admin", "ADMIN"), null, 1, 10);
        assertEquals(1, result.records().size());
        var view = result.records().get(0);
        assertEquals(15L, view.courseId());
        assertEquals(0, new BigDecimal("82.5").compareTo(view.usualScore()));
        assertEquals(0, new BigDecimal("76.0").compareTo(view.experimentScore()));
        assertEquals(0, new BigDecimal("80.0").compareTo(view.finalScore()));
        assertEquals(30, view.usualWeight());
        assertEquals(10, view.experimentWeight());
        assertEquals(60, view.finalWeight());
    }
}
