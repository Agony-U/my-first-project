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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** GradeService 单元测试：状态机/越权/提交校验/改分留痕/补考不变式/查询隔离。 */
class GradeServiceTest {

    private static final Long ADMIN_ID = 1L;
    private static final Long TEACHER_USER_ID = 13L;

    private GradeMapper gradeMapper;
    private GradeChangeLogMapper gradeChangeLogMapper;
    private EnrollmentMapper enrollmentMapper;
    private TeachingClassMapper teachingClassMapper;
    private TeacherMapper teacherMapper;
    private CourseMapper courseMapper;
    private StudentMapper studentMapper;
    private SysUserMapper sysUserMapper;
    private StatsService statsService;
    private GradeService service;

    private Grade grade;

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @BeforeEach
    void setUp() {
        gradeMapper = mock(GradeMapper.class);
        gradeChangeLogMapper = mock(GradeChangeLogMapper.class);
        enrollmentMapper = mock(EnrollmentMapper.class);
        teachingClassMapper = mock(TeachingClassMapper.class);
        teacherMapper = mock(TeacherMapper.class);
        courseMapper = mock(CourseMapper.class);
        studentMapper = mock(StudentMapper.class);
        sysUserMapper = mock(SysUserMapper.class);
        statsService = mock(StatsService.class);
        service = new GradeService(gradeMapper, gradeChangeLogMapper, enrollmentMapper, teachingClassMapper,
                teacherMapper, courseMapper, studentMapper, sysUserMapper, statsService);

        grade = new Grade();
        grade.setId(100L);
        grade.setEnrollmentId(9L);
        grade.setStatus("DRAFT");
        when(gradeMapper.selectById(100L)).thenReturn(grade);
        when(gradeMapper.selectByIdForUpdate(100L)).thenReturn(grade);

        Enrollment enrollment = new Enrollment();
        enrollment.setId(9L);
        enrollment.setStudentId(4L);
        enrollment.setTeachingClassId(21L);
        enrollment.setStatus("SELECTED");
        enrollment.setIsRetake(0);
        when(enrollmentMapper.selectById(9L)).thenReturn(enrollment);

        TeachingClass tc = new TeachingClass();
        tc.setId(21L);
        tc.setTeacherId(1L);
        tc.setCourseId(15L);
        when(teachingClassMapper.selectById(21L)).thenReturn(tc);

        Course course = new Course();
        course.setId(15L);
        course.setCode("C15");
        course.setName("高等数学");
        course.setCredit(bd("3"));
        course.setUsualWeight(20);
        course.setExperimentWeight(20);
        course.setFinalWeight(60);
        when(courseMapper.selectById(15L)).thenReturn(course);

        Teacher teacher = new Teacher();
        teacher.setId(1L);
        teacher.setUserId(TEACHER_USER_ID);
        when(teacherMapper.selectOne(any())).thenReturn(teacher);

        SysUser admin = new SysUser();
        admin.setId(ADMIN_ID);
        admin.setRole("ADMIN");
        when(sysUserMapper.selectById(ADMIN_ID)).thenReturn(admin);
    }

    private void published(String total) {
        grade.setStatus("PUBLISHED");
        grade.setUsualScore(bd("80"));
        grade.setExperimentScore(bd("80"));
        grade.setFinalScore(bd("80"));
        grade.setTotalScore(bd(total).setScale(1)); // DECIMAL(4,1) 落库标度
        grade.setGradePoint(GradeCalc.pointOf(bd(total)));
    }

    // ---------- saveDraft ----------

    @Test
    void saveDraftComputesTotalAndPoint() {
        Grade result = service.saveDraft(TEACHER_USER_ID, 100L, new ScoreInput(bd("85"), bd("90"), bd("88")));
        assertThat(result.getTotalScore()).isEqualByComparingTo("87.8");
        assertThat(result.getGradePoint()).isEqualByComparingTo("3.78");
        assertThat(result.getStatus()).isEqualTo("DRAFT");
        verify(gradeMapper).updateById(grade);
        verify(gradeMapper).selectByIdForUpdate(100L);
    }

    @Test
    void saveDraftRejectsNonDraft() {
        grade.setStatus("SUBMITTED");
        assertThatThrownBy(() -> service.saveDraft(TEACHER_USER_ID, 100L, new ScoreInput(bd("85"), bd("90"), bd("88"))))
                .isInstanceOf(BizException.class).hasMessage("仅草稿状态可录入成绩");
        verify(gradeMapper, never()).updateById(any(Grade.class));
    }

    @Test
    void saveDraftRejectsOtherTeacher() {
        TeachingClass other = new TeachingClass();
        other.setId(21L);
        other.setTeacherId(2L); // 本人教师档案 id=1，教学班属于 id=2
        other.setCourseId(15L);
        when(teachingClassMapper.selectById(21L)).thenReturn(other);
        BizException ex = catchThrowableOfType(() -> service.saveDraft(TEACHER_USER_ID, 100L, new ScoreInput(bd("85"), bd("90"), bd("88"))), BizException.class);
        assertThat(ex.getCode()).isEqualTo(403);
    }

    @Test
    void saveDraftRejectsMissingTeacherProfile() {
        when(teacherMapper.selectOne(any())).thenReturn(null);
        BizException ex = catchThrowableOfType(() -> service.saveDraft(TEACHER_USER_ID, 100L, new ScoreInput(bd("85"), bd("90"), bd("88"))), BizException.class);
        // lead 裁定：未绑定档案统一 400（原断言 403；业务前置条件而非授权失败，非掩盖回归）
        assertThat(ex.getCode()).isEqualTo(400);
    }

    @Test
    void saveDraftRejectsOutOfRange() {
        assertThatThrownBy(() -> service.saveDraft(TEACHER_USER_ID, 100L, new ScoreInput(bd("85"), bd("90"), bd("105"))))
                .isInstanceOf(BizException.class).hasMessage("成绩必须在0到100之间");
    }

    @Test
    void saveDraftNormalizesZeroWeightToNull() {
        Course c = courseMapper.selectById(15L);
        c.setUsualWeight(0);
        c.setExperimentWeight(20);
        c.setFinalWeight(80);
        Grade result = service.saveDraft(TEACHER_USER_ID, 100L, new ScoreInput(bd("90"), bd("80"), bd("90")));
        assertThat(result.getUsualScore()).isNull(); // 权重0项即便给了分也归一为 null
        assertThat(result.getTotalScore()).isEqualByComparingTo("88.0");
    }

    @Test
    void saveDraftAllowsPartialScores() {
        Grade result = service.saveDraft(TEACHER_USER_ID, 100L, new ScoreInput(bd("85"), bd("90"), null));
        assertThat(result.getTotalScore()).isNull();
        assertThat(result.getGradePoint()).isNull();
        assertThat(result.getUsualScore()).isEqualByComparingTo("85");
    }

    @Test
    void saveDraftRejectsMissingGrade() {
        when(gradeMapper.selectById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.saveDraft(TEACHER_USER_ID, 404L, new ScoreInput(bd("85"), bd("90"), bd("88"))))
                .isInstanceOf(BizException.class).hasMessage("成绩不存在");
    }

    // ---------- submit ----------

    @Test
    void submitRejectsMissingRequired() {
        grade.setUsualScore(bd("85"));
        grade.setExperimentScore(bd("90"));
        assertThatThrownBy(() -> service.submit(TEACHER_USER_ID, 100L))
                .isInstanceOf(BizException.class).hasMessage("成绩未录全，无法提交");
        assertThat(grade.getStatus()).isEqualTo("DRAFT");
    }

    @Test
    void submitSuccessClearsRejectReason() {
        grade.setUsualScore(bd("85"));
        grade.setExperimentScore(bd("90"));
        grade.setFinalScore(bd("88"));
        grade.setRejectReason("旧驳回理由");
        Grade result = service.submit(TEACHER_USER_ID, 100L);
        assertThat(result.getStatus()).isEqualTo("SUBMITTED");
        assertThat(result.getSubmittedAt()).isNotNull();
        assertThat(result.getTotalScore()).isEqualByComparingTo("87.8");
        assertThat(result.getGradePoint()).isEqualByComparingTo("3.78");
        assertThat(result.getRejectReason()).isNull();
        verify(gradeMapper).selectByIdForUpdate(100L);
    }

    @Test
    void submitRejectsNonDraft() {
        published("80");
        assertThatThrownBy(() -> service.submit(TEACHER_USER_ID, 100L))
                .isInstanceOf(BizException.class).hasMessage("仅草稿状态可提交");
    }

    @Test
    void submitRejectsOtherTeacher() {
        TeachingClass other = new TeachingClass();
        other.setId(21L);
        other.setTeacherId(2L);
        other.setCourseId(15L);
        when(teachingClassMapper.selectById(21L)).thenReturn(other);
        BizException ex = catchThrowableOfType(() -> service.submit(TEACHER_USER_ID, 100L), BizException.class);
        assertThat(ex.getCode()).isEqualTo(403);
    }

    // ---------- review ----------

    @Test
    void reviewApprovePublishes() {
        grade.setStatus("SUBMITTED");
        Grade result = service.review(ADMIN_ID, 100L, true, null);
        assertThat(result.getStatus()).isEqualTo("PUBLISHED");
        assertThat(result.getPublishedAt()).isNotNull();
        verify(gradeMapper).selectByIdForUpdate(100L);
    }

    @Test
    void reviewRejectRequiresReason() {
        grade.setStatus("SUBMITTED");
        assertThatThrownBy(() -> service.review(ADMIN_ID, 100L, false, "  "))
                .isInstanceOf(BizException.class).hasMessage("驳回必须填写理由");
        assertThat(grade.getStatus()).isEqualTo("SUBMITTED");
    }

    @Test
    void reviewRejectBackToDraft() {
        grade.setStatus("SUBMITTED");
        Grade result = service.review(ADMIN_ID, 100L, false, "期末卷面核分有误");
        assertThat(result.getStatus()).isEqualTo("DRAFT");
        assertThat(result.getRejectReason()).isEqualTo("期末卷面核分有误");
        assertThat(result.getPublishedAt()).isNull();
    }

    @Test
    void reviewRejectsNonSubmitted() {
        assertThatThrownBy(() -> service.review(ADMIN_ID, 100L, true, null))
                .isInstanceOf(BizException.class).hasMessage("仅已提交状态可审核");
    }

    @Test
    void reviewRejectsNonAdmin() {
        SysUser teacherUser = new SysUser();
        teacherUser.setId(TEACHER_USER_ID);
        teacherUser.setRole("TEACHER");
        when(sysUserMapper.selectById(TEACHER_USER_ID)).thenReturn(teacherUser);
        grade.setStatus("SUBMITTED");
        BizException ex = catchThrowableOfType(() -> service.review(TEACHER_USER_ID, 100L, true, null), BizException.class);
        assertThat(ex.getCode()).isEqualTo(403);
    }

    // ---------- changePublished ----------

    @Test
    void changePublishedRejectsNonAdmin() {
        published("80");
        BizException ex = catchThrowableOfType(() -> service.changePublished(TEACHER_USER_ID, 100L,
                new ScoreInput(bd("85"), bd("80"), bd("80")), "核分更正"), BizException.class);
        assertThat(ex.getCode()).isEqualTo(403);
        verify(gradeChangeLogMapper, never()).insert(any(GradeChangeLog.class));
    }

    @Test
    void changePublishedRequiresReason() {
        published("80");
        assertThatThrownBy(() -> service.changePublished(ADMIN_ID, 100L, new ScoreInput(bd("85"), bd("80"), bd("80")), " "))
                .isInstanceOf(BizException.class).hasMessage("改分必须填写理由");
    }

    @Test
    void changePublishedRejectsNonPublished() {
        grade.setStatus("SUBMITTED");
        assertThatThrownBy(() -> service.changePublished(ADMIN_ID, 100L, new ScoreInput(bd("85"), bd("80"), bd("80")), "核分更正"))
                .isInstanceOf(BizException.class).hasMessage("仅已发布成绩可改分");
    }

    @Test
    void changePublishedWritesFieldLogs() {
        published("80"); // usual/experiment/final=80, total=80.0, point=3.00
        Grade result = service.changePublished(ADMIN_ID, 100L, new ScoreInput(bd("85"), bd("80"), bd("80")), "核分更正");
        assertThat(result.getTotalScore()).isEqualByComparingTo("81.0");
        assertThat(result.getGradePoint()).isEqualByComparingTo("3.10");
        assertThat(result.getStatus()).isEqualTo("PUBLISHED");
        verify(gradeMapper).selectByIdForUpdate(100L);
        ArgumentCaptor<GradeChangeLog> captor = ArgumentCaptor.forClass(GradeChangeLog.class);
        verify(gradeChangeLogMapper, times(3)).insert(captor.capture()); // usual_score/total_score/grade_point 三个变化字段
        List<GradeChangeLog> logs = captor.getAllValues();
        assertThat(logs).extracting(GradeChangeLog::getField)
                .containsExactlyInAnyOrder("usual_score", "total_score", "grade_point");
        for (GradeChangeLog log : logs) {
            assertThat(log.getGradeId()).isEqualTo(100L);
            assertThat(log.getOperatorId()).isEqualTo(ADMIN_ID);
            assertThat(log.getReason()).isEqualTo("核分更正");
            assertThat(log.getCreatedAt()).isNotNull();
        }
        GradeChangeLog usual = logs.stream().filter(l -> l.getField().equals("usual_score")).findFirst().orElseThrow();
        assertThat(usual.getOldValue()).isEqualTo("80");
        assertThat(usual.getNewValue()).isEqualTo("85");
        GradeChangeLog total = logs.stream().filter(l -> l.getField().equals("total_score")).findFirst().orElseThrow();
        assertThat(total.getOldValue()).isEqualTo("80.0");
        assertThat(total.getNewValue()).isEqualTo("81.0");
    }

    @Test
    void changePublishedRequiresFullScores() {
        published("80");
        assertThatThrownBy(() -> service.changePublished(ADMIN_ID, 100L, new ScoreInput(bd("85"), bd("80"), null), "核分更正"))
                .isInstanceOf(BizException.class).hasMessage("成绩未录全，无法改分");
        verify(gradeChangeLogMapper, never()).insert(any(GradeChangeLog.class));
    }

    // ---------- final-fix F8：改分提至及格后清空陈旧补考字段 ----------

    @Test
    void changePublishedToPassClearsFailedMakeup() {
        published("50");
        grade.setMakeupScore(bd("55"));
        grade.setIsMakeupPassed(0);
        Grade result = service.changePublished(ADMIN_ID, 100L, new ScoreInput(bd("85"), bd("80"), bd("80")), "核分更正");
        assertThat(result.getTotalScore()).isEqualByComparingTo("81.0");
        assertThat(result.getMakeupScore()).isNull();
        assertThat(result.getIsMakeupPassed()).isEqualTo(0);
        assertThat(GradeCalc.effectiveTotal(result)).isEqualByComparingTo("81.0");
        verify(gradeMapper).updateById(grade);
    }

    @Test
    void changePublishedToExactly60ClearsPassedMakeup() {
        published("50");
        grade.setMakeupScore(bd("70"));
        grade.setIsMakeupPassed(1);
        Grade result = service.changePublished(ADMIN_ID, 100L, new ScoreInput(bd("60"), bd("60"), bd("60")), "核分更正");
        assertThat(result.getTotalScore()).isEqualByComparingTo("60.0");
        assertThat(result.getMakeupScore()).isNull();
        assertThat(result.getIsMakeupPassed()).isEqualTo(0);
        assertThat(GradeCalc.effectiveTotal(result)).isEqualByComparingTo("60.0");
    }

    @Test
    void changePublishedStillFailingKeepsMakeup() {
        published("50");
        grade.setMakeupScore(bd("55"));
        grade.setIsMakeupPassed(0);
        Grade result = service.changePublished(ADMIN_ID, 100L, new ScoreInput(bd("55"), bd("50"), bd("50")), "核分更正");
        assertThat(result.getTotalScore()).isEqualByComparingTo("51.0");
        assertThat(result.getMakeupScore()).isEqualByComparingTo("55");
        assertThat(result.getIsMakeupPassed()).isEqualTo(0);
        assertThat(GradeCalc.effectiveTotal(result)).isEqualByComparingTo("51.0");
    }

    // ---------- enterMakeup ----------

    @Test
    void enterMakeupRejectsPassedTotal() {
        published("80");
        assertThatThrownBy(() -> service.enterMakeup(TEACHER_USER_ID, 100L, bd("70")))
                .isInstanceOf(BizException.class).hasMessage("总评成绩及格，不具备补考资格");
    }

    @Test
    void enterMakeupPassedSetsScoreAndFlag() {
        published("50");
        Grade result = service.enterMakeup(TEACHER_USER_ID, 100L, bd("70"));
        // 不变式：makeup_score>=60 ⟺ is_makeup_passed=1，二者同时回填
        assertThat(result.getMakeupScore()).isEqualByComparingTo("70");
        assertThat(result.getIsMakeupPassed()).isEqualTo(1);
        assertThat(GradeCalc.effectiveTotal(result)).isEqualByComparingTo("60");
        verify(gradeMapper).selectByIdForUpdate(100L);
    }

    @Test
    void enterMakeupFailedKeepsScoreFlagZero() {
        published("50");
        Grade result = service.enterMakeup(TEACHER_USER_ID, 100L, bd("55"));
        assertThat(result.getMakeupScore()).isEqualByComparingTo("55");
        assertThat(result.getIsMakeupPassed()).isEqualTo(0);
        assertThat(GradeCalc.effectiveTotal(result)).isEqualByComparingTo("50");
    }

    @Test
    void enterMakeupRejectsNonPublished() {
        grade.setTotalScore(bd("50"));
        assertThatThrownBy(() -> service.enterMakeup(TEACHER_USER_ID, 100L, bd("70")))
                .isInstanceOf(BizException.class).hasMessage("仅已发布成绩可录入补考");
    }

    @Test
    void enterMakeupRejectsOtherTeacher() {
        published("50");
        TeachingClass other = new TeachingClass();
        other.setId(21L);
        other.setTeacherId(2L);
        other.setCourseId(15L);
        when(teachingClassMapper.selectById(21L)).thenReturn(other);
        BizException ex = catchThrowableOfType(() -> service.enterMakeup(TEACHER_USER_ID, 100L, bd("70")), BizException.class);
        assertThat(ex.getCode()).isEqualTo(403);
    }

    @Test
    void enterMakeupRejectsOutOfRange() {
        published("50");
        assertThatThrownBy(() -> service.enterMakeup(TEACHER_USER_ID, 100L, bd("105")))
                .isInstanceOf(BizException.class).hasMessage("成绩必须在0到100之间");
    }

    @Test
    void enterMakeupRejectsNull() {
        published("50");
        assertThatThrownBy(() -> service.enterMakeup(TEACHER_USER_ID, 100L, null))
                .isInstanceOf(BizException.class).hasMessage("补考成绩不能为空");
    }

    // ---------- 查询 ----------

    @Test
    void pageForUserTeacherCannotQueryOthersClass() {
        TeachingClass own = teachingClassMapper.selectById(21L);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(own));
        LoginUser user = new LoginUser(TEACHER_USER_ID, "T002", "TEACHER");
        BizException ex = catchThrowableOfType(() -> service.pageForUser(user, 22L, null, 1, 10), BizException.class);
        assertThat(ex.getCode()).isEqualTo(403);
    }

    @Test
    void pageForUserTeacherOwnClassWithStudentInfo() {
        TeachingClass own = teachingClassMapper.selectById(21L);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(own));
        Enrollment e = enrollmentMapper.selectById(9L);
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(e));
        Page<Grade> p = new Page<>(1, 10);
        p.setRecords(List.of(grade));
        p.setTotal(1);
        when(gradeMapper.selectPage(any(), any())).thenReturn(p);
        Student student = new Student();
        student.setId(4L);
        student.setStudentNo("2023010102");
        student.setName("张伟");
        when(studentMapper.selectList(any())).thenReturn(List.of(student));
        Course c = courseMapper.selectById(15L);
        when(courseMapper.selectList(any())).thenReturn(List.of(c));
        LoginUser user = new LoginUser(TEACHER_USER_ID, "T002", "TEACHER");
        PageResult<GradeView> result = service.pageForUser(user, null, null, 1, 10);
        assertThat(result.total()).isEqualTo(1);
        GradeView view = result.records().get(0);
        assertThat(view.studentName()).isEqualTo("张伟");
        assertThat(view.courseName()).isEqualTo("高等数学");
        assertThat(view.teachingClassId()).isEqualTo(21L);
    }

    @Test
    void myGradesComputesGpaWithMakeupAndNullRanks() {
        Enrollment e1 = enrollmentMapper.selectById(9L);
        Enrollment e2 = new Enrollment();
        e2.setId(10L);
        e2.setStudentId(4L);
        e2.setTeachingClassId(22L);
        e2.setStatus("SELECTED");
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(e1, e2));
        Grade g1 = new Grade();
        g1.setId(100L);
        g1.setEnrollmentId(9L);
        g1.setStatus("PUBLISHED");
        g1.setTotalScore(bd("80"));
        Grade g2 = new Grade();
        g2.setId(101L);
        g2.setEnrollmentId(10L);
        g2.setStatus("PUBLISHED");
        g2.setTotalScore(bd("55"));
        g2.setMakeupScore(bd("70")); // 补考过 → effective 60 → 绩点 1.0
        g2.setIsMakeupPassed(1);
        when(gradeMapper.selectList(any())).thenReturn(List.of(g1, g2));
        TeachingClass tc1 = teachingClassMapper.selectById(21L);
        TeachingClass tc2 = new TeachingClass();
        tc2.setId(22L);
        tc2.setTeacherId(1L);
        tc2.setCourseId(16L);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(tc1, tc2));
        Course c1 = courseMapper.selectById(15L);
        c1.setCredit(bd("2"));
        Course c2 = new Course();
        c2.setId(16L);
        c2.setCode("C16");
        c2.setName("数据结构");
        c2.setCredit(bd("3"));
        when(courseMapper.selectList(any())).thenReturn(List.of(c1, c2));
        Student student = new Student();
        student.setId(4L);
        student.setStudentNo("2023010102");
        student.setName("张伟");
        when(studentMapper.selectList(any())).thenReturn(List.of(student));
        when(statsService.classRank(4L)).thenReturn(null); // 占位排名（Mockito 对 Long 默认回 0，须显式置 null）
        when(statsService.majorRank(4L)).thenReturn(null);
        MyGradesView view = service.myGrades(4L);
        assertThat(view.grades()).hasSize(2);
        // (3.0×2 + 1.0×3)/5 = 1.80
        assertThat(view.gpa()).isEqualByComparingTo("1.80");
        assertThat(view.classRank()).isNull();
        assertThat(view.majorRank()).isNull();
    }

    // ---------- 修复轮 Important#1：学生列表强制 PUBLISHED + 视图剔除内部驳回理由 ----------

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void pageForUserStudentForcesPublishedIgnoringRequestedStatus() {
        Student student = new Student();
        student.setId(4L);
        when(studentMapper.selectOne(any())).thenReturn(student);
        Enrollment e = enrollmentMapper.selectById(9L);
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(e));
        Page<Grade> p = new Page<>(1, 10);
        p.setRecords(List.of());
        p.setTotal(0);
        when(gradeMapper.selectPage(any(), any())).thenReturn(p);
        LoginUser user = new LoginUser(3L, "2023010101", "STUDENT");
        service.pageForUser(user, null, "DRAFT", 1, 10); // 请求 DRAFT 应被忽略
        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(gradeMapper).selectPage(any(), captor.capture());
        QueryWrapper wrapper = captor.getValue();
        wrapper.getSqlSegment(); // 触发渲染后再断言参数
        assertThat(wrapper.getSqlSegment()).contains("status");
        assertThat(wrapper.getParamNameValuePairs().containsValue("PUBLISHED")).isTrue();
        assertThat(wrapper.getParamNameValuePairs().containsValue("DRAFT")).isFalse();
    }

    // ---------- final-fix F9：未绑定学生档案返回 400（与 CurrentStudentResolver 一致） ----------

    @Test
    void pageForUserStudentUnboundThrows400() {
        when(studentMapper.selectOne(any())).thenReturn(null);
        LoginUser user = new LoginUser(3L, "2023010101", "STUDENT");
        BizException ex = catchThrowableOfType(() -> service.pageForUser(user, null, null, 1, 10), BizException.class);
        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex).hasMessage("当前账号未绑定学生档案");
    }

    @Test
    void pageForUserTeacherUnboundThrows400() {
        when(teacherMapper.selectOne(any())).thenReturn(null);
        LoginUser user = new LoginUser(13L, "T002", "TEACHER");
        BizException ex = catchThrowableOfType(() -> service.pageForUser(user, null, null, 1, 10), BizException.class);
        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex).hasMessage("当前账号未绑定教师档案");
    }

    @Test
    void pageForUserStudentViewHidesRejectReason() {
        Student student = new Student();
        student.setId(4L);
        when(studentMapper.selectOne(any())).thenReturn(student);
        Enrollment e = enrollmentMapper.selectById(9L);
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(e));
        Grade published = new Grade();
        published.setId(100L);
        published.setEnrollmentId(9L);
        published.setStatus("PUBLISHED");
        published.setTotalScore(bd("80"));
        published.setRejectReason("内部驳回理由");
        Page<Grade> p = new Page<>(1, 10);
        p.setRecords(List.of(published));
        p.setTotal(1);
        when(gradeMapper.selectPage(any(), any())).thenReturn(p);
        Student info = new Student();
        info.setId(4L);
        info.setStudentNo("2023010102");
        info.setName("张伟");
        when(studentMapper.selectList(any())).thenReturn(List.of(info));
        TeachingClass tc = teachingClassMapper.selectById(21L);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(tc));
        Course c = courseMapper.selectById(15L);
        when(courseMapper.selectList(any())).thenReturn(List.of(c));
        LoginUser user = new LoginUser(3L, "2023010101", "STUDENT");
        PageResult<GradeView> result = service.pageForUser(user, null, null, 1, 10);
        assertThat(result.records()).hasSize(1);
        assertThat(result.records().get(0).rejectReason()).isNull();
    }

    @Test
    void myGradesHidesRejectReason() {
        Enrollment e = enrollmentMapper.selectById(9L);
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(e));
        Grade g = new Grade();
        g.setId(100L);
        g.setEnrollmentId(9L);
        g.setStatus("PUBLISHED");
        g.setTotalScore(bd("80"));
        g.setRejectReason("内部驳回理由");
        when(gradeMapper.selectList(any())).thenReturn(List.of(g));
        TeachingClass tc = teachingClassMapper.selectById(21L);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(tc));
        Course c = courseMapper.selectById(15L);
        when(courseMapper.selectList(any())).thenReturn(List.of(c));
        Student info = new Student();
        info.setId(4L);
        info.setStudentNo("2023010102");
        info.setName("张伟");
        when(studentMapper.selectList(any())).thenReturn(List.of(info));
        when(statsService.classRank(4L)).thenReturn(null);
        when(statsService.majorRank(4L)).thenReturn(null);
        MyGradesView view = service.myGrades(4L);
        assertThat(view.grades()).hasSize(1);
        assertThat(view.grades().get(0).rejectReason()).isNull();
    }

    @Test
    void pageForUserTeacherViewKeepsRejectReason() {
        // 净化只作用于学生视图：教师/管理员仍可见驳回理由
        grade.setRejectReason("录入有误，请复核");
        TeachingClass tc = teachingClassMapper.selectById(21L);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(tc));
        Enrollment e = enrollmentMapper.selectById(9L);
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(e));
        Page<Grade> p = new Page<>(1, 10);
        p.setRecords(List.of(grade));
        p.setTotal(1);
        when(gradeMapper.selectPage(any(), any())).thenReturn(p);
        Student info = new Student();
        info.setId(4L);
        info.setStudentNo("2023010102");
        info.setName("张伟");
        when(studentMapper.selectList(any())).thenReturn(List.of(info));
        Course c = courseMapper.selectById(15L);
        when(courseMapper.selectList(any())).thenReturn(List.of(c));
        LoginUser user = new LoginUser(TEACHER_USER_ID, "T002", "TEACHER");
        PageResult<GradeView> result = service.pageForUser(user, null, null, 1, 10);
        assertThat(result.records().get(0).rejectReason()).isEqualTo("录入有误，请复核");
    }

    // ---------- 修复轮 Minor#5：补考资格 null 总评分支消息拆分 ----------

    @Test
    void enterMakeupRejectsNullTotalWithDistinctMessage() {
        grade.setStatus("PUBLISHED");
        grade.setTotalScore(null);
        BizException ex = catchThrowableOfType(
                () -> service.enterMakeup(TEACHER_USER_ID, 100L, bd("70")), BizException.class);
        assertThat(ex.getMessage()).isEqualTo("成绩未录全，不具备补考资格");
    }
}
