package com.jxust.grade.service;

import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.stats.*;
import com.jxust.grade.entity.*;
import com.jxust.grade.mapper.*;
import com.jxust.grade.security.LoginUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * StatsService 单元测试：mock mapper 返回固定成绩集，精确断言分布桶/及格率/优秀率/GPA 排名/
 * 重修取最高/补考 effectiveTotal=60 参与及格率/classRank/majorRank 名次/已获学分口径/学期趋势/只算 PUBLISHED。
 * 夹具：d1(m1:c1,c2) d2(m2:c3)；s1,s2,s3∈c1 s5∈c2 s4∈c3；course1(3学分,20/20/60) course2(2学分,20/0/80)；
 * tc1(course1,t1,sem1) tc2(course1,t1,sem2) tc3(course2,t2,sem1)。
 */
class StatsServiceTest {

    private GradeMapper gradeMapper;
    private EnrollmentMapper enrollmentMapper;
    private TeachingClassMapper teachingClassMapper;
    private CourseMapper courseMapper;
    private StudentMapper studentMapper;
    private ClassInfoMapper classInfoMapper;
    private MajorMapper majorMapper;
    private DepartmentMapper departmentMapper;
    private SemesterMapper semesterMapper;
    private TeacherMapper teacherMapper;
    private GradeAppealMapper gradeAppealMapper;
    private StatsService service;

    private static BigDecimal bd(String v) { return new BigDecimal(v); }

    private static Student student(long id, long classId, String no, String name) {
        Student s = new Student(); s.setId(id); s.setClassId(classId); s.setStudentNo(no); s.setName(name); s.setStatus("在读"); return s;
    }
    private static Course course(long id, String name, String credit, int uw, int ew, int fw) {
        Course c = new Course(); c.setId(id); c.setName(name); c.setCredit(bd(credit)); c.setUsualWeight(uw); c.setExperimentWeight(ew); c.setFinalWeight(fw); return c;
    }
    private static TeachingClass tc(long id, long courseId, long teacherId, long semesterId) {
        TeachingClass t = new TeachingClass(); t.setId(id); t.setCourseId(courseId); t.setTeacherId(teacherId); t.setSemesterId(semesterId); return t;
    }
    private static Enrollment enr(long id, long studentId, long tcId, int retake) {
        Enrollment e = new Enrollment(); e.setId(id); e.setStudentId(studentId); e.setTeachingClassId(tcId); e.setIsRetake(retake); e.setStatus("SELECTED"); return e;
    }
    private static Grade grade(long id, long enrId, String status, String total, String makeup, Integer passed) {
        Grade g = new Grade(); g.setId(id); g.setEnrollmentId(enrId); g.setStatus(status);
        g.setTotalScore(total == null ? null : bd(total));
        g.setMakeupScore(makeup == null ? null : bd(makeup)); g.setIsMakeupPassed(passed); return g;
    }
    private static ClassInfo ci(long id, long majorId, String name) { ClassInfo c = new ClassInfo(); c.setId(id); c.setMajorId(majorId); c.setName(name); return c; }
    private static Major major(long id, long deptId) { Major m = new Major(); m.setId(id); m.setDepartmentId(deptId); return m; }
    private static Department dept(long id, String name) { Department d = new Department(); d.setId(id); d.setName(name); return d; }
    private static Semester sem(long id, String name) { Semester s = new Semester(); s.setId(id); s.setName(name); return s; }

    @BeforeEach
    void setUp() {
        gradeMapper = mock(GradeMapper.class);
        enrollmentMapper = mock(EnrollmentMapper.class);
        teachingClassMapper = mock(TeachingClassMapper.class);
        courseMapper = mock(CourseMapper.class);
        studentMapper = mock(StudentMapper.class);
        classInfoMapper = mock(ClassInfoMapper.class);
        majorMapper = mock(MajorMapper.class);
        departmentMapper = mock(DepartmentMapper.class);
        semesterMapper = mock(SemesterMapper.class);
        teacherMapper = mock(TeacherMapper.class);
        gradeAppealMapper = mock(GradeAppealMapper.class);
        service = new StatsService(gradeMapper, enrollmentMapper, teachingClassMapper, courseMapper, studentMapper,
                classInfoMapper, majorMapper, departmentMapper, semesterMapper, teacherMapper, gradeAppealMapper);

        List<Student> students = List.of(student(1,1,"S01","张三"), student(2,1,"S02","李四"),
                student(3,1,"S03","王五"), student(4,3,"S04","赵六"), student(5,2,"S05","钱七"));
        List<Course> courses = List.of(course(1,"数据结构","3",20,20,60), course(2,"操作系统","2",20,0,80));
        List<TeachingClass> tcs = List.of(tc(1,1,1,1), tc(2,1,1,2), tc(3,2,2,1));
        List<ClassInfo> classes = List.of(ci(1,1,"计科2301"), ci(2,1,"计科2302"), ci(3,2,"软工2301"));
        List<Major> majors = List.of(major(1,1), major(2,2));
        List<Department> depts = List.of(dept(1,"计算机学院"), dept(2,"软件学院"));
        List<Semester> sems = List.of(sem(1,"2026-2027学年第一学期"), sem(2,"2026-2027学年第二学期"));
        List<Enrollment> enrs = List.of(enr(1,1,1,0), enr(2,2,1,0), enr(3,3,1,0), enr(4,1,2,1),
                enr(5,3,3,0), enr(6,4,3,0), enr(7,5,1,0), enr(8,4,1,0), enr(9,2,3,0));
        // g1 补考通过 eff60；g4 重修 eff85；g8 DRAFT/g9 SUBMITTED 须被排除
        List<Grade> grades = List.of(
                grade(1,1,"PUBLISHED","50","75",1),
                grade(2,2,"PUBLISHED","90",null,null),
                grade(3,3,"PUBLISHED","70",null,null),
                grade(4,4,"PUBLISHED","85",null,null),
                grade(5,5,"PUBLISHED","80",null,null),
                grade(6,6,"PUBLISHED","55",null,null),
                grade(7,7,"PUBLISHED","80",null,null),
                grade(8,8,"DRAFT","100",null,null),
                grade(9,9,"SUBMITTED","95",null,null));

        when(studentMapper.selectList(any())).thenReturn(students);
        when(courseMapper.selectList(any())).thenReturn(courses);
        when(teachingClassMapper.selectList(any())).thenReturn(tcs);
        when(classInfoMapper.selectList(any())).thenReturn(classes);
        when(majorMapper.selectList(any())).thenReturn(majors);
        when(departmentMapper.selectList(any())).thenReturn(depts);
        when(semesterMapper.selectList(any())).thenReturn(sems);
        when(enrollmentMapper.selectList(any())).thenReturn(enrs);
        when(gradeMapper.selectList(any())).thenReturn(grades);
        for (Student s : students) when(studentMapper.selectById(s.getId())).thenReturn(s);
        for (Course c : courses) when(courseMapper.selectById(c.getId())).thenReturn(c);
        for (TeachingClass t : tcs) when(teachingClassMapper.selectById(t.getId())).thenReturn(t);
        for (ClassInfo c : classes) when(classInfoMapper.selectById(c.getId())).thenReturn(c);

        Teacher t1 = new Teacher(); t1.setId(1L); t1.setUserId(13L);
        when(teacherMapper.selectOne(any())).thenReturn(t1);

        when(studentMapper.selectCount(any())).thenReturn(5L);
        when(teacherMapper.selectCount(any())).thenReturn(2L);
        when(courseMapper.selectCount(any())).thenReturn(2L);
        when(teachingClassMapper.selectCount(any())).thenReturn(3L);
        when(gradeMapper.selectCount(any())).thenReturn(1L);
        when(gradeAppealMapper.selectCount(any())).thenReturn(2L);
        when(enrollmentMapper.countCurrentSemesterSelected()).thenReturn(7L);
    }

    private static LoginUser admin() { return new LoginUser(1L, "admin", "ADMIN"); }
    private static LoginUser teacher() { return new LoginUser(13L, "T002", "TEACHER"); }

    @Test
    void overviewCounts() {
        OverviewStats o = service.overview();
        assertThat(o).isNotNull();
        assertThat(o.studentCount()).isEqualTo(5L);
        assertThat(o.teacherCount()).isEqualTo(2L);
        assertThat(o.courseCount()).isEqualTo(2L);
        assertThat(o.teachingClassCount()).isEqualTo(3L);
        assertThat(o.currentSemesterSelectedCount()).isEqualTo(7L);
        assertThat(o.submittedGradeCount()).isEqualTo(1L);
        assertThat(o.pendingAppealCount()).isEqualTo(2L);
    }

    @Test
    void courseStatsAdminTc1BucketsAndRates() {
        CourseStats s = service.courseStats(admin(), 1L);
        assertThat(s).isNotNull();
        assertThat(s.gradedCount()).isEqualTo(4L); // g1,g2,g3,g7；g8 DRAFT 排除
        assertThat(s.avgScore()).isEqualByComparingTo("75.00");
        assertThat(s.passRate()).isEqualByComparingTo("100.00");
        assertThat(s.excellentRate()).isEqualByComparingTo("25.00");
        assertThat(s.distribution()).extracting(BucketCount::label).containsExactly("<60","60-69","70-79","80-89","90-100");
        assertThat(s.distribution()).extracting(BucketCount::count).containsExactly(0L,1L,1L,1L,1L);
    }

    @Test
    void courseStatsTc3ExcludesSubmitted() {
        CourseStats s = service.courseStats(admin(), 3L);
        assertThat(s.gradedCount()).isEqualTo(2L); // g5(80),g6(55)；g9 SUBMITTED 排除
        assertThat(s.avgScore()).isEqualByComparingTo("67.50");
        assertThat(s.passRate()).isEqualByComparingTo("50.00");
        assertThat(s.excellentRate()).isEqualByComparingTo("0.00");
        assertThat(s.distribution()).extracting(BucketCount::count).containsExactly(1L,0L,0L,1L,0L);
    }

    @Test
    void courseStatsTeacherOwnOk() {
        assertThat(service.courseStats(teacher(), 1L).gradedCount()).isEqualTo(4L);
    }

    @Test
    void courseStatsTeacherNonOwn403() {
        BizException ex = catchThrowableOfType(() -> service.courseStats(teacher(), 3L), BizException.class);
        assertThat(ex).isNotNull();
        assertThat(ex.getCode()).isEqualTo(403);
    }

    @Test
    void courseStatsTeacherUnboundThrows400() {
        when(teacherMapper.selectOne(any())).thenReturn(null);
        // lead 裁定：未绑定档案统一 400（业务前置条件而非授权失败）
        BizException ex = catchThrowableOfType(() -> service.courseStats(teacher(), 1L), BizException.class);
        assertThat(ex).isNotNull();
        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex).hasMessage("当前账号未绑定教师档案");
    }

    @Test
    void byClassRankingAndDistribution() {
        ClassStats s = service.byClass(1L);
        assertThat(s).isNotNull();
        assertThat(s.studentCount()).isEqualTo(3L);
        assertThat(s.ranking()).extracting(StudentRankItem::studentNo).containsExactly("S02","S01","S03");
        assertThat(s.ranking()).extracting(StudentRankItem::rank).containsExactly(1L,2L,3L);
        assertThat(s.ranking()).extracting(StudentRankItem::gpa).containsExactly(bd("4.00"),bd("3.50"),bd("2.40"));
        assertThat(s.ranking()).extracting(StudentRankItem::earnedCredits).containsExactly(bd("3"),bd("3"),bd("5"));
        assertThat(s.distribution()).extracting(BucketCount::count).containsExactly(0L,1L,1L,2L,1L);
    }

    @Test
    void classRankPrecise() {
        assertThat(service.classRank(2L)).isEqualTo(1L);
        assertThat(service.classRank(1L)).isEqualTo(2L);
        assertThat(service.classRank(3L)).isEqualTo(3L);
    }

    @Test
    void majorRankPrecise() {
        // m1: s2(4.00) s1(3.50) s5(3.00) s3(2.40)；s4 属 m2 不参与
        assertThat(service.majorRank(2L)).isEqualTo(1L);
        assertThat(service.majorRank(1L)).isEqualTo(2L);
        assertThat(service.majorRank(5L)).isEqualTo(3L);
        assertThat(service.majorRank(3L)).isEqualTo(4L);
    }

    @Test
    void ungradedStudentIsNotRankedOrListedInClassRanking() {
        Student s6 = student(6,1,"S00","新入学未公布");
        when(studentMapper.selectList(any())).thenReturn(List.of(
                student(1,1,"S01","张三"), student(2,1,"S02","李四"),
                student(3,1,"S03","王五"), student(4,3,"S04","赵六"),
                student(5,2,"S05","钱七"), s6));
        when(studentMapper.selectById(6L)).thenReturn(s6);

        ClassStats stats = service.byClass(1L);
        assertThat(stats.studentCount()).isEqualTo(4L);
        assertThat(stats.ranking()).extracting(StudentRankItem::studentNo).containsExactly("S02","S01","S03");
        assertThat(service.classRank(6L)).isNull();
        assertThat(service.majorRank(6L)).isNull();
        StudentMeStats me = service.studentMe(6L);
        assertThat(me.classRank()).isNull();
        assertThat(me.majorRank()).isNull();
    }

    @Test
    void studentMeGpaCreditsRanksTrend() {
        StudentMeStats s = service.studentMe(1L);
        assertThat(s).isNotNull();
        assertThat(s.gpa()).isEqualByComparingTo("3.50"); // 重修取最高 85
        assertThat(s.earnedCredits()).isEqualByComparingTo("3");
        assertThat(s.classRank()).isEqualTo(2L);
        assertThat(s.majorRank()).isEqualTo(2L);
        assertThat(s.semesterTrend()).extracting(SemesterTrend::semesterId).containsExactly(1L,2L);
        assertThat(s.semesterTrend()).extracting(SemesterTrend::gpa).containsExactly(bd("1.00"),bd("3.50")); // sem1 补考 eff60→1.00
    }

    @Test
    void byDepartmentAggregates() {
        List<DepartmentStats> list = service.byDepartment();
        assertThat(list).hasSize(2);
        DepartmentStats d1 = list.stream().filter(d -> d.departmentId() == 1L).findFirst().orElseThrow();
        assertThat(d1.studentCount()).isEqualTo(4L);
        assertThat(d1.gradeCount()).isEqualTo(6L);
        assertThat(d1.avgScore()).isEqualByComparingTo("77.50");
        assertThat(d1.passRate()).isEqualByComparingTo("100.00");
        assertThat(d1.avgGpa()).isEqualByComparingTo("3.23");
        DepartmentStats d2 = list.stream().filter(d -> d.departmentId() == 2L).findFirst().orElseThrow();
        assertThat(d2.studentCount()).isEqualTo(1L);
        assertThat(d2.gradeCount()).isEqualTo(1L);
        assertThat(d2.avgScore()).isEqualByComparingTo("55.00");
        assertThat(d2.passRate()).isEqualByComparingTo("0.00");
        assertThat(d2.avgGpa()).isEqualByComparingTo("0.00");
    }

    @Test
    void semesterTrendAdminAvg() {
        List<SemesterTrend> list = service.semesterTrend();
        assertThat(list).hasSize(2);
        assertThat(list.get(0).semesterId()).isEqualTo(1L);
        assertThat(list.get(0).gpa()).isEqualByComparingTo("2.08");
        assertThat(list.get(1).semesterId()).isEqualTo(2L);
        assertThat(list.get(1).gpa()).isEqualByComparingTo("3.50");
    }
}
