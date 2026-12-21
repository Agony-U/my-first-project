package com.jxust.grade.service;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.ExportFile;
import com.jxust.grade.entity.*;
import com.jxust.grade.mapper.*;
import com.jxust.grade.security.CurrentStudentResolver;
import com.jxust.grade.security.LoginUser;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Excel 导出（Task10，EasyExcel write-only）：班级成绩表 / 个人成绩单。
 * 只导出 PUBLISHED 成绩，总分用 GradeCalc.effectiveTotal（补考按60）、绩点 pointOf(effective)。
 * 教师导出限本人教学班（服务层 403）；学生成绩单经 CurrentStudentResolver 取本人 id，杜绝越权。
 * 权重0列显示「—」；补考通过标注「补考60」；重修标注「重修」。
 */
@Service
public class ExportService {

    private static final String PUBLISHED = "PUBLISHED";
    private static final BigDecimal SIXTY = new BigDecimal("60");
    private static final String DASH = "—";

    private final GradeMapper gradeMapper;
    private final EnrollmentMapper enrollmentMapper;
    private final TeachingClassMapper teachingClassMapper;
    private final CourseMapper courseMapper;
    private final StudentMapper studentMapper;
    private final SemesterMapper semesterMapper;
    private final TeacherMapper teacherMapper;
    private final CurrentStudentResolver studentResolver;

    public ExportService(GradeMapper gradeMapper, EnrollmentMapper enrollmentMapper, TeachingClassMapper teachingClassMapper,
                         CourseMapper courseMapper, StudentMapper studentMapper, SemesterMapper semesterMapper,
                         TeacherMapper teacherMapper, CurrentStudentResolver studentResolver) {
        this.gradeMapper = gradeMapper;
        this.enrollmentMapper = enrollmentMapper;
        this.teachingClassMapper = teachingClassMapper;
        this.courseMapper = courseMapper;
        this.studentMapper = studentMapper;
        this.semesterMapper = semesterMapper;
        this.teacherMapper = teacherMapper;
        this.studentResolver = studentResolver;
    }

    /** 班级成绩表：ADMIN 或 TEACHER 本人班；列 学号/姓名/平时/实验/期末/总分/绩点/状态/补考/重修。 */
    public ExportFile classGrades(LoginUser user, Long teachingClassId) {
        TeachingClass tc = teachingClassMapper.selectById(teachingClassId);
        if (tc == null) {
            throw new BizException("教学班不存在");
        }
        if ("TEACHER".equals(user.role())) {
            Teacher t = teacherMapper.selectOne(new QueryWrapper<Teacher>().eq("user_id", user.id()));
            if (t == null) {
                throw new BizException(403, "当前账号未绑定教师档案");
            }
            if (!t.getId().equals(tc.getTeacherId())) {
                throw new BizException(403, "无权导出他人教学班成绩");
            }
        }
        Course course = courseMapper.selectById(tc.getCourseId());
        List<Enrollment> enrs = enrollmentMapper.selectList(new QueryWrapper<Enrollment>().eq("teaching_class_id", teachingClassId))
                .stream().filter(e -> teachingClassId.equals(e.getTeachingClassId())).toList();
        Map<Long, Enrollment> enrById = enrs.stream().collect(Collectors.toMap(Enrollment::getId, Function.identity()));
        List<Long> enrIds = enrs.stream().map(Enrollment::getId).toList();
        List<Grade> grades = enrIds.isEmpty() ? List.of()
                : gradeMapper.selectList(new QueryWrapper<Grade>().in("enrollment_id", enrIds))
                .stream().filter(g -> PUBLISHED.equals(g.getStatus()) && enrIds.contains(g.getEnrollmentId())).toList();
        Map<Long, Student> stuMap = studentMapper.selectList(new QueryWrapper<Student>())
                .stream().collect(Collectors.toMap(Student::getId, Function.identity()));
        List<Grade> sorted = new ArrayList<>(grades);
        sorted.sort(Comparator.comparing(g -> {
            Enrollment e = enrById.get(g.getEnrollmentId());
            Student s = e == null ? null : stuMap.get(e.getStudentId());
            return s == null ? "" : s.getStudentNo();
        }));
        List<List<String>> head = headers("学号", "姓名", "平时", "实验", "期末", "总分", "绩点", "状态", "补考", "重修");
        List<List<Object>> data = new ArrayList<>();
        for (Grade g : sorted) {
            Enrollment e = enrById.get(g.getEnrollmentId());
            Student s = e == null ? null : stuMap.get(e.getStudentId());
            BigDecimal eff = GradeCalc.effectiveTotal(g);
            BigDecimal point = GradeCalc.pointOf(eff);
            data.add(List.of(
                    s == null ? DASH : s.getStudentNo(),
                    s == null ? DASH : s.getName(),
                    scoreCell(course == null ? null : course.getUsualWeight(), g.getUsualScore()),
                    scoreCell(course == null ? null : course.getExperimentWeight(), g.getExperimentScore()),
                    scoreCell(course == null ? null : course.getFinalWeight(), g.getFinalScore()),
                    eff == null ? DASH : eff,
                    point == null ? DASH : point,
                    statusZh(g.getStatus()),
                    makeupLabel(g),
                    retakeLabel(e)));
        }
        String filename = (course == null ? "教学班" : course.getName()) + "成绩表.xlsx";
        return new ExportFile(filename, write(head, data, "成绩"));
    }

    /** 个人成绩单：STUDENT 本人；按学期分组（学期名小标题行），末尾 GPA 汇总 + 已获学分。 */
    public ExportFile transcript(LoginUser user) {
        Long studentId = studentResolver.resolve(user);
        Student student = studentMapper.selectById(studentId);
        List<Enrollment> enrs = enrollmentMapper.selectList(new QueryWrapper<Enrollment>().eq("student_id", studentId))
                .stream().filter(e -> studentId.equals(e.getStudentId())).toList();
        Map<Long, Enrollment> enrById = enrs.stream().collect(Collectors.toMap(Enrollment::getId, Function.identity()));
        List<Long> enrIds = enrs.stream().map(Enrollment::getId).toList();
        List<Grade> grades = enrIds.isEmpty() ? List.of()
                : gradeMapper.selectList(new QueryWrapper<Grade>().in("enrollment_id", enrIds))
                .stream().filter(g -> PUBLISHED.equals(g.getStatus()) && enrIds.contains(g.getEnrollmentId())).toList();
        Map<Long, TeachingClass> tcMap = teachingClassMapper.selectList(new QueryWrapper<TeachingClass>())
                .stream().collect(Collectors.toMap(TeachingClass::getId, Function.identity()));
        Map<Long, Course> courseMap = courseMapper.selectList(new QueryWrapper<Course>())
                .stream().collect(Collectors.toMap(Course::getId, Function.identity()));
        Map<Long, Semester> semMap = semesterMapper.selectList(new QueryWrapper<Semester>())
                .stream().collect(Collectors.toMap(Semester::getId, Function.identity()));
        Map<Long, List<Grade>> bySem = new TreeMap<>();
        for (Grade g : grades) {
            Enrollment e = enrById.get(g.getEnrollmentId());
            TeachingClass tc = e == null ? null : tcMap.get(e.getTeachingClassId());
            if (tc == null) {
                continue;
            }
            bySem.computeIfAbsent(tc.getSemesterId(), k -> new ArrayList<>()).add(g);
        }
        List<List<String>> head = headers("课程", "学分", "平时", "实验", "期末", "总分", "绩点", "补考", "重修");
        List<List<Object>> data = new ArrayList<>();
        List<GradeCalc.GpaItem> items = new ArrayList<>();
        for (Map.Entry<Long, List<Grade>> en : bySem.entrySet()) {
            Semester s = semMap.get(en.getKey());
            data.add(pad(List.of(s == null ? "" : s.getName()), head.size()));
            List<Grade> semGrades = new ArrayList<>(en.getValue());
            semGrades.sort(Comparator.comparing(g -> {
                Enrollment e = enrById.get(g.getEnrollmentId());
                TeachingClass tc = e == null ? null : tcMap.get(e.getTeachingClassId());
                Course c = tc == null ? null : courseMap.get(tc.getCourseId());
                return c == null ? "" : c.getName();
            }));
            for (Grade g : semGrades) {
                Enrollment e = enrById.get(g.getEnrollmentId());
                TeachingClass tc = e == null ? null : tcMap.get(e.getTeachingClassId());
                Course c = tc == null ? null : courseMap.get(tc.getCourseId());
                BigDecimal eff = GradeCalc.effectiveTotal(g);
                BigDecimal point = GradeCalc.pointOf(eff);
                data.add(List.of(
                        c == null ? DASH : c.getName(),
                        c == null || c.getCredit() == null ? DASH : c.getCredit(),
                        scoreCell(c == null ? null : c.getUsualWeight(), g.getUsualScore()),
                        scoreCell(c == null ? null : c.getExperimentWeight(), g.getExperimentScore()),
                        scoreCell(c == null ? null : c.getFinalWeight(), g.getFinalScore()),
                        eff == null ? DASH : eff,
                        point == null ? DASH : point,
                        makeupLabel(g),
                        retakeLabel(e)));
                if (c != null) {
                    items.add(new GradeCalc.GpaItem(c.getId(), eff, c.getCredit()));
                }
            }
        }
        BigDecimal gpa = GradeCalc.gpaOf(items);
        BigDecimal earned = earnedCredits(items);
        data.add(pad(List.of("GPA", gpa), head.size()));
        data.add(pad(List.of("已获学分", earned), head.size()));
        String filename = (student == null ? "学生" : student.getName()) + "成绩单.xlsx";
        return new ExportFile(filename, write(head, data, "成绩单"));
    }

    // ---------- 内部工具 ----------

    private BigDecimal earnedCredits(List<GradeCalc.GpaItem> items) {
        Map<Long, BigDecimal> best = new HashMap<>();
        Map<Long, BigDecimal> creditByCourse = new HashMap<>();
        for (GradeCalc.GpaItem it : items) {
            if (it.courseId() == null || it.effectiveTotal() == null) {
                continue;
            }
            creditByCourse.put(it.courseId(), it.credit());
            BigDecimal cur = best.get(it.courseId());
            if (cur == null || it.effectiveTotal().compareTo(cur) > 0) {
                best.put(it.courseId(), it.effectiveTotal());
            }
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> en : best.entrySet()) {
            if (en.getValue().compareTo(SIXTY) >= 0) {
                BigDecimal cr = creditByCourse.get(en.getKey());
                if (cr != null) {
                    sum = sum.add(cr);
                }
            }
        }
        return sum;
    }

    private Object scoreCell(Integer weight, BigDecimal score) {
        if (weight == null || weight == 0) {
            return DASH;
        }
        return score == null ? DASH : score;
    }

    private String makeupLabel(Grade g) {
        if (g.getIsMakeupPassed() != null && g.getIsMakeupPassed() == 1) {
            return "补考60";
        }
        if (g.getMakeupScore() != null) {
            return g.getMakeupScore().toPlainString();
        }
        return DASH;
    }

    private String retakeLabel(Enrollment e) {
        return e != null && e.getIsRetake() != null && e.getIsRetake() == 1 ? "重修" : DASH;
    }

    private String statusZh(String status) {
        if ("DRAFT".equals(status)) return "草稿";
        if ("SUBMITTED".equals(status)) return "已提交";
        if (PUBLISHED.equals(status)) return "已发布";
        return status == null ? DASH : status;
    }

    private List<List<String>> headers(String... cols) {
        List<List<String>> head = new ArrayList<>();
        for (String c : cols) {
            head.add(List.of(c));
        }
        return head;
    }

    private List<Object> pad(List<?> row, int size) {
        List<Object> out = new ArrayList<>(row);
        while (out.size() < size) {
            out.add("");
        }
        return out;
    }

    private byte[] write(List<List<String>> head, List<List<Object>> data, String sheetName) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out).head(head).sheet(sheetName).doWrite(data);
        return out.toByteArray();
    }
}