package com.jxust.grade.service;

import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.ExportFile;
import com.jxust.grade.entity.*;
import com.jxust.grade.mapper.*;
import com.jxust.grade.security.CurrentStudentResolver;
import com.jxust.grade.security.LoginUser;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** ExportService 纯单元：真实写 xlsx 到 ByteArrayOutputStream，POI 读回断言表头/补考/重修/权重0/GPA汇总。 */
class ExportServiceTest {

    private GradeMapper gradeMapper;
    private EnrollmentMapper enrollmentMapper;
    private TeachingClassMapper teachingClassMapper;
    private CourseMapper courseMapper;
    private StudentMapper studentMapper;
    private SemesterMapper semesterMapper;
    private TeacherMapper teacherMapper;
    private CurrentStudentResolver studentResolver;
    private ExportService exportService;

    private final LoginUser admin = new LoginUser(1L, "admin", "ADMIN");
    private final LoginUser teacher1 = new LoginUser(13L, "T002", "TEACHER");
    private final LoginUser studentUser = new LoginUser(20L, "S01", "STUDENT");

    private static BigDecimal bd(String s) { return new BigDecimal(s); }

    private static Course course(long id, String name, String credit, int uw, int ew, int fw) {
        Course c = new Course();
        c.setId(id); c.setName(name); c.setCode("C" + id); c.setCredit(bd(credit));
        c.setUsualWeight(uw); c.setExperimentWeight(ew); c.setFinalWeight(fw);
        return c;
    }

    private static TeachingClass tc(long id, long courseId, long teacherId, long semesterId) {
        TeachingClass t = new TeachingClass();
        t.setId(id); t.setCourseId(courseId); t.setTeacherId(teacherId); t.setSemesterId(semesterId);
        return t;
    }

    private static Enrollment enr(long id, long studentId, long tcId, int retake) {
        Enrollment e = new Enrollment();
        e.setId(id); e.setStudentId(studentId); e.setTeachingClassId(tcId); e.setIsRetake(retake); e.setStatus("SELECTED");
        return e;
    }

    private static Grade grade(long id, long enrId, String status, String usual, String exp, String fin, String total, String makeup, Integer passed) {
        Grade g = new Grade();
        g.setId(id); g.setEnrollmentId(enrId); g.setStatus(status);
        g.setUsualScore(usual == null ? null : bd(usual));
        g.setExperimentScore(exp == null ? null : bd(exp));
        g.setFinalScore(fin == null ? null : bd(fin));
        g.setTotalScore(total == null ? null : bd(total));
        g.setMakeupScore(makeup == null ? null : bd(makeup));
        g.setIsMakeupPassed(passed);
        return g;
    }

    private static Student student(long id, String no, String name) {
        Student s = new Student();
        s.setId(id); s.setStudentNo(no); s.setName(name); s.setClassId(1L);
        return s;
    }

    private static Semester sem(long id, String name) {
        Semester s = new Semester();
        s.setId(id); s.setName(name);
        return s;
    }

    @BeforeEach
    void setUp() {
        gradeMapper = mock(GradeMapper.class);
        enrollmentMapper = mock(EnrollmentMapper.class);
        teachingClassMapper = mock(TeachingClassMapper.class);
        courseMapper = mock(CourseMapper.class);
        studentMapper = mock(StudentMapper.class);
        semesterMapper = mock(SemesterMapper.class);
        teacherMapper = mock(TeacherMapper.class);
        studentResolver = mock(CurrentStudentResolver.class);
        exportService = new ExportService(gradeMapper, enrollmentMapper, teachingClassMapper, courseMapper,
                studentMapper, semesterMapper, teacherMapper, studentResolver);

        Course c1 = course(1L, "数据结构", "3", 20, 20, 60);
        Course c2 = course(2L, "体育", "2", 20, 0, 80);
        when(courseMapper.selectById(1L)).thenReturn(c1);
        when(courseMapper.selectById(2L)).thenReturn(c2);
        when(courseMapper.selectList(any())).thenReturn(List.of(c1, c2));

        TeachingClass tc1 = tc(1L, 1L, 1L, 1L);
        TeachingClass tc2 = tc(2L, 2L, 1L, 2L);
        TeachingClass tc3 = tc(3L, 1L, 2L, 1L);
        when(teachingClassMapper.selectById(1L)).thenReturn(tc1);
        when(teachingClassMapper.selectById(2L)).thenReturn(tc2);
        when(teachingClassMapper.selectById(3L)).thenReturn(tc3);
        when(teachingClassMapper.selectList(any())).thenReturn(List.of(tc1, tc2, tc3));

        Enrollment e1 = enr(1L, 1L, 1L, 0);
        Enrollment e2 = enr(2L, 2L, 1L, 1);
        Enrollment e3 = enr(3L, 1L, 2L, 0);
        Enrollment e4 = enr(4L, 1L, 3L, 0);
        when(enrollmentMapper.selectList(any())).thenReturn(List.of(e1, e2, e3, e4));

        Grade g1 = grade(1L, 1L, "PUBLISHED", "80", "80", "80", "80", null, null);
        Grade g2 = grade(2L, 2L, "PUBLISHED", "50", "50", "50", "50", "75", 1);
        Grade g3 = grade(3L, 3L, "PUBLISHED", "90", null, "90", "90", null, null);
        Grade g4 = grade(4L, 4L, "DRAFT", "100", "100", "100", "100", null, null);
        when(gradeMapper.selectList(any())).thenReturn(List.of(g1, g2, g3, g4));

        Student s1 = student(1L, "S01", "张三");
        Student s2 = student(2L, "S02", "李四");
        when(studentMapper.selectById(1L)).thenReturn(s1);
        when(studentMapper.selectList(any())).thenReturn(List.of(s1, s2));

        when(semesterMapper.selectList(any())).thenReturn(List.of(sem(1L, "2026-2027第一学期"), sem(2L, "2026-2027第二学期")));

        Teacher t1 = new Teacher();
        t1.setId(1L); t1.setUserId(13L);
        when(teacherMapper.selectOne(any())).thenReturn(t1);
        when(studentResolver.resolve(any())).thenReturn(1L);
    }

    private static Sheet sheet(byte[] bytes) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            return wb.getSheetAt(0);
        }
    }

    private static String text(Row row, int idx) {
        Cell c = row.getCell(idx);
        if (c == null) return "";
        if (c.getCellType() == CellType.STRING) return c.getStringCellValue();
        if (c.getCellType() == CellType.NUMERIC) {
            double d = c.getNumericCellValue();
            return d == Math.rint(d) ? String.valueOf((long) d) : BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
        }
        return "";
    }

    private static Row findRow(Sheet sheet, int col, String value) {
        for (Row r : sheet) {
            if (value.equals(text(r, col))) return r;
        }
        return null;
    }

    @Test
    void classGrades_admin_writesNonEmptyXlsxWithHeaders() throws Exception {
        ExportFile f = exportService.classGrades(admin, 1L);
        assertThat(f).isNotNull();
        assertThat(f.content()).isNotEmpty();
        assertThat(f.filename()).endsWith(".xlsx");
        Sheet s = sheet(f.content());
        Row header = s.getRow(0);
        assertThat(text(header, 8)).isEqualTo("补考");
        assertThat(text(header, 9)).isEqualTo("重修");
        assertThat(text(header, 0)).isEqualTo("学号");
        assertThat(text(header, 5)).isEqualTo("总分");
        // 两条已发布成绩（g1/g2），草稿 g4 不属于 tc1
        assertThat(s.getLastRowNum()).isEqualTo(2);
    }

    @Test
    void classGrades_makeupPassedShows补考60_retakeShows重修_effectiveTotal() throws Exception {
        Sheet s = sheet(exportService.classGrades(admin, 1L).content());
        Row s02 = findRow(s, 0, "S02");
        assertThat(s02).isNotNull();
        assertThat(text(s02, 8)).isEqualTo("补考60");
        assertThat(text(s02, 9)).isEqualTo("重修");
        assertThat(text(s02, 7)).isEqualTo("已发布");
        assertThat(s02.getCell(5).getNumericCellValue()).isEqualTo(60.0);
        Row s01 = findRow(s, 0, "S01");
        assertThat(s01.getCell(5).getNumericCellValue()).isEqualTo(80.0);
        assertThat(s01.getCell(6).getNumericCellValue()).isEqualTo(3.0);
    }

    @Test
    void classGrades_raisedToPassWithClearedMakeupShowsDash() throws Exception {
        // final-fix F8：管理员把不及格成绩改到及格并清空补考字段后，导出不再出现补考标注
        Grade raised = grade(2L, 2L, "PUBLISHED", "85", "80", "80", "81", null, 0);
        Grade normal = grade(1L, 1L, "PUBLISHED", "80", "80", "80", "80", null, null);
        when(gradeMapper.selectList(any())).thenReturn(List.of(normal, raised));
        Sheet s = sheet(exportService.classGrades(admin, 1L).content());
        Row s02 = findRow(s, 0, "S02");
        assertThat(s02).isNotNull();
        assertThat(text(s02, 8)).isEqualTo("—");
        assertThat(s02.getCell(5).getNumericCellValue()).isEqualTo(81.0);
    }

    @Test
    void classGrades_weightZeroColumnShowsDash() throws Exception {
        Sheet s = sheet(exportService.classGrades(admin, 2L).content());
        Row r = findRow(s, 0, "S01");
        assertThat(r).isNotNull();
        assertThat(text(r, 3)).isEqualTo("—");
        assertThat(r.getCell(5).getNumericCellValue()).isEqualTo(90.0);
    }

    @Test
    void classGrades_teacherNonOwn_throws403() {
        assertThatThrownBy(() -> exportService.classGrades(teacher1, 3L))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getCode()).isEqualTo(403));
    }

    @Test
    void classGrades_teacherUnbound_throws400() {
        when(teacherMapper.selectOne(any())).thenReturn(null);
        // lead 裁定：未绑定档案统一 400（业务前置条件而非授权失败）
        assertThatThrownBy(() -> exportService.classGrades(teacher1, 1L))
                .isInstanceOf(BizException.class)
                .hasMessage("当前账号未绑定教师档案")
                .satisfies(e -> assertThat(((BizException) e).getCode()).isEqualTo(400));
    }

    @Test
    void classGrades_teacherOwn_ok() throws Exception {
        ExportFile f = exportService.classGrades(teacher1, 1L);
        assertThat(f.content()).isNotEmpty();
    }

    @Test
    void transcript_groupsBySemesterWithGpaAndCredits() throws Exception {
        ExportFile f = exportService.transcript(studentUser);
        assertThat(f.content()).isNotEmpty();
        assertThat(f.filename()).endsWith(".xlsx");
        Sheet s = sheet(f.content());
        Row header = s.getRow(0);
        assertThat(text(header, 7)).isEqualTo("补考");
        assertThat(text(header, 8)).isEqualTo("重修");
        assertThat(text(header, 0)).isEqualTo("课程");
        // 学期小标题行
        assertThat(findRow(s, 0, "2026-2027第一学期")).isNotNull();
        assertThat(findRow(s, 0, "2026-2027第二学期")).isNotNull();
        // GPA 汇总行 + 已获学分
        Row gpaRow = findRow(s, 0, "GPA");
        assertThat(gpaRow).isNotNull();
        assertThat(gpaRow.getCell(1).getNumericCellValue()).isEqualTo(3.4);
        Row credRow = findRow(s, 0, "已获学分");
        assertThat(credRow).isNotNull();
        assertThat(credRow.getCell(1).getNumericCellValue()).isEqualTo(5.0);
        // 体育课权重0实验列 —
        Row pe = findRow(s, 0, "体育");
        assertThat(pe).isNotNull();
        assertThat(text(pe, 3)).isEqualTo("—");
        // 仅已发布：数据结构出现一次（g1），草稿 g4 不计
        long dsRows = java.util.stream.StreamSupport.stream(s.spliterator(), false)
                .filter(r -> "数据结构".equals(text(r, 0))).count();
        assertThat(dsRows).isEqualTo(1);
    }
}
