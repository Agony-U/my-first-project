package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.stats.*;
import com.jxust.grade.entity.*;
import com.jxust.grade.mapper.*;
import com.jxust.grade.security.LoginUser;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 统计服务（Task10）：概览/学院/班级/课程/学生本人/学期趋势 + 班级与专业排名。
 * 只算 PUBLISHED 成绩，一律用 GradeCalc.effectiveTotal（补考按60）；GPA/重修取最高沿用 GradeCalc.gpaOf。
 * ~1500 选课规模在 service 内存聚合（selectList 非分页，不受 maxLimit=100 截断）；排名 GPA 降序、同分按学号升序，1 起。
 * 教师课程统计限本人教学班（服务层 403），与 @PreAuthorize 双保险。
 */
@Service
public class StatsService {

    private static final String PUBLISHED = "PUBLISHED";
    private static final String SUBMITTED = "SUBMITTED";
    private static final BigDecimal SIXTY = new BigDecimal("60");
    private static final BigDecimal SEVENTY = new BigDecimal("70");
    private static final BigDecimal EIGHTY = new BigDecimal("80");
    private static final BigDecimal NINETY = new BigDecimal("90");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final String[] BUCKET_LABELS = {"<60", "60-69", "70-79", "80-89", "90-100"};

    private final GradeMapper gradeMapper;
    private final EnrollmentMapper enrollmentMapper;
    private final TeachingClassMapper teachingClassMapper;
    private final CourseMapper courseMapper;
    private final StudentMapper studentMapper;
    private final ClassInfoMapper classInfoMapper;
    private final MajorMapper majorMapper;
    private final DepartmentMapper departmentMapper;
    private final SemesterMapper semesterMapper;
    private final TeacherMapper teacherMapper;
    private final GradeAppealMapper gradeAppealMapper;

    public StatsService(GradeMapper gradeMapper, EnrollmentMapper enrollmentMapper, TeachingClassMapper teachingClassMapper,
                        CourseMapper courseMapper, StudentMapper studentMapper, ClassInfoMapper classInfoMapper,
                        MajorMapper majorMapper, DepartmentMapper departmentMapper, SemesterMapper semesterMapper,
                        TeacherMapper teacherMapper, GradeAppealMapper gradeAppealMapper) {
        this.gradeMapper = gradeMapper;
        this.enrollmentMapper = enrollmentMapper;
        this.teachingClassMapper = teachingClassMapper;
        this.courseMapper = courseMapper;
        this.studentMapper = studentMapper;
        this.classInfoMapper = classInfoMapper;
        this.majorMapper = majorMapper;
        this.departmentMapper = departmentMapper;
        this.semesterMapper = semesterMapper;
        this.teacherMapper = teacherMapper;
        this.gradeAppealMapper = gradeAppealMapper;
    }

    /** 一条已发布成绩的完整上下文（成绩→选课→教学班→课程→学生）+ effectiveTotal。 */
    private record Ctx(Grade grade, Enrollment enrollment, TeachingClass tc, Course course, Student student, BigDecimal effective) {
    }

    /** 加载全部 PUBLISHED 成绩并批量装配上下文，避免 N+1。Java 侧再过滤 status 防 mock 超集。 */
    private List<Ctx> publishedCtxs() {
        List<Grade> published = gradeMapper.selectList(new QueryWrapper<Grade>().eq("status", PUBLISHED))
                .stream().filter(g -> PUBLISHED.equals(g.getStatus())).toList();
        if (published.isEmpty()) {
            return List.of();
        }
        List<Long> enrIds = published.stream().map(Grade::getEnrollmentId).distinct().toList();
        Map<Long, Enrollment> enrMap = enrollmentMapper.selectList(new QueryWrapper<Enrollment>().in("id", enrIds))
                .stream().collect(Collectors.toMap(Enrollment::getId, Function.identity()));
        List<Long> tcIds = enrMap.values().stream().map(Enrollment::getTeachingClassId).distinct().toList();
        Map<Long, TeachingClass> tcMap = tcIds.isEmpty() ? Map.of()
                : teachingClassMapper.selectList(new QueryWrapper<TeachingClass>().in("id", tcIds))
                .stream().collect(Collectors.toMap(TeachingClass::getId, Function.identity()));
        List<Long> courseIds = tcMap.values().stream().map(TeachingClass::getCourseId).distinct().toList();
        Map<Long, Course> courseMap = courseIds.isEmpty() ? Map.of()
                : courseMapper.selectList(new QueryWrapper<Course>().in("id", courseIds))
                .stream().collect(Collectors.toMap(Course::getId, Function.identity()));
        List<Long> stuIds = enrMap.values().stream().map(Enrollment::getStudentId).distinct().toList();
        Map<Long, Student> stuMap = stuIds.isEmpty() ? Map.of()
                : studentMapper.selectList(new QueryWrapper<Student>().in("id", stuIds))
                .stream().collect(Collectors.toMap(Student::getId, Function.identity()));
        List<Ctx> ctxs = new ArrayList<>();
        for (Grade g : published) {
            Enrollment e = enrMap.get(g.getEnrollmentId());
            if (e == null) {
                continue;
            }
            TeachingClass t = tcMap.get(e.getTeachingClassId());
            Course c = t == null ? null : courseMap.get(t.getCourseId());
            Student s = stuMap.get(e.getStudentId());
            ctxs.add(new Ctx(g, e, t, c, s, GradeCalc.effectiveTotal(g)));
        }
        return ctxs;
    }

    private Map<Long, BigDecimal> gpaByStudent(List<Ctx> ctxs) {
        Map<Long, List<GradeCalc.GpaItem>> byStudent = new HashMap<>();
        for (Ctx c : ctxs) {
            if (c.student() == null || c.course() == null) {
                continue;
            }
            byStudent.computeIfAbsent(c.student().getId(), k -> new ArrayList<>())
                    .add(new GradeCalc.GpaItem(c.course().getId(), c.effective(), c.course().getCredit()));
        }
        Map<Long, BigDecimal> gpa = new HashMap<>();
        for (Map.Entry<Long, List<GradeCalc.GpaItem>> en : byStudent.entrySet()) {
            gpa.put(en.getKey(), GradeCalc.gpaOf(en.getValue()));
        }
        return gpa;
    }

    /** 已获学分：按 courseId 取最高 effectiveTotal，>=60 计该课学分（与 MyGrades earnedCredits 口径一致）。 */
    private BigDecimal earnedCreditsOf(List<Ctx> studentCtxs) {
        Map<Long, BigDecimal> best = new HashMap<>();
        Map<Long, BigDecimal> creditByCourse = new HashMap<>();
        for (Ctx c : studentCtxs) {
            if (c.course() == null || c.effective() == null) {
                continue;
            }
            Long cid = c.course().getId();
            creditByCourse.put(cid, c.course().getCredit());
            BigDecimal cur = best.get(cid);
            if (cur == null || c.effective().compareTo(cur) > 0) {
                best.put(cid, c.effective());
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

    private List<BucketCount> buckets(List<BigDecimal> effectives) {
        long[] counts = new long[5];
        for (BigDecimal v : effectives) {
            if (v == null) {
                continue;
            }
            if (v.compareTo(SIXTY) < 0) {
                counts[0]++;
            } else if (v.compareTo(SEVENTY) < 0) {
                counts[1]++;
            } else if (v.compareTo(EIGHTY) < 0) {
                counts[2]++;
            } else if (v.compareTo(NINETY) < 0) {
                counts[3]++;
            } else {
                counts[4]++;
            }
        }
        List<BucketCount> out = new ArrayList<>();
        for (int i = 0; i < BUCKET_LABELS.length; i++) {
            out.add(new BucketCount(BUCKET_LABELS[i], counts[i]));
        }
        return out;
    }

    private BigDecimal avg(List<BigDecimal> vals) {
        List<BigDecimal> nonNull = vals.stream().filter(Objects::nonNull).toList();
        if (nonNull.isEmpty()) {
            return null;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal v : nonNull) {
            sum = sum.add(v);
        }
        return sum.divide(BigDecimal.valueOf(nonNull.size()), 2, RoundingMode.HALF_UP);
    }

    /** 百分比 0-100，2 位 HALF_UP；分母 0 返回 0.00。 */
    private BigDecimal pct(long numerator, long denominator) {
        if (denominator == 0) {
            return ZERO;
        }
        return BigDecimal.valueOf(numerator).multiply(HUNDRED)
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    /** GPA 降序、同分按学号升序，返回 target 的 1 起名次；仅统计已有已发布成绩的学生，未公布返回 null。 */
    private Long rankWithin(List<Student> peers, Map<Long, BigDecimal> gpaMap, Long targetId) {
        if (!gpaMap.containsKey(targetId)) {
            return null;
        }
        List<Student> sorted = new ArrayList<>();
        for (Student s : peers) {
            if (gpaMap.containsKey(s.getId())) {
                sorted.add(s);
            }
        }
        sorted.sort((a, b) -> {
            BigDecimal ga = gpaMap.get(a.getId());
            BigDecimal gb = gpaMap.get(b.getId());
            int cmp = gb.compareTo(ga);
            if (cmp != 0) {
                return cmp;
            }
            return a.getStudentNo().compareTo(b.getStudentNo());
        });
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).getId().equals(targetId)) {
                return (long) (i + 1);
            }
        }
        return null;
    }

    private List<Student> allStudents() {
        return studentMapper.selectList(new QueryWrapper<Student>());
    }

    private Map<Long, ClassInfo> allClasses() {
        return classInfoMapper.selectList(new QueryWrapper<ClassInfo>())
                .stream().collect(Collectors.toMap(ClassInfo::getId, Function.identity()));
    }

    // ---------- 公开统计端点 ----------

    public OverviewStats overview() {
        long studentCount = studentMapper.selectCount(new QueryWrapper<Student>());
        long teacherCount = teacherMapper.selectCount(new QueryWrapper<Teacher>());
        long courseCount = courseMapper.selectCount(new QueryWrapper<Course>());
        long teachingClassCount = teachingClassMapper.selectCount(new QueryWrapper<TeachingClass>());
        long currentSelected = enrollmentMapper.countCurrentSemesterSelected();
        long submitted = gradeMapper.selectCount(new QueryWrapper<Grade>().eq("status", SUBMITTED));
        long pending = gradeAppealMapper.selectCount(new QueryWrapper<GradeAppeal>().eq("status", "PENDING"));
        return new OverviewStats(studentCount, teacherCount, courseCount, teachingClassCount, currentSelected, submitted, pending);
    }

    public List<DepartmentStats> byDepartment() {
        List<Ctx> ctxs = publishedCtxs();
        Map<Long, BigDecimal> gpaMap = gpaByStudent(ctxs);
        List<Student> students = allStudents();
        Map<Long, ClassInfo> classMap = allClasses();
        Map<Long, Major> majorMap = majorMapper.selectList(new QueryWrapper<Major>())
                .stream().collect(Collectors.toMap(Major::getId, Function.identity()));
        Map<Long, Long> stuDept = new HashMap<>();
        for (Student s : students) {
            ClassInfo ci = classMap.get(s.getClassId());
            Major m = ci == null ? null : majorMap.get(ci.getMajorId());
            if (m != null) {
                stuDept.put(s.getId(), m.getDepartmentId());
            }
        }
        List<DepartmentStats> out = new ArrayList<>();
        for (Department d : departmentMapper.selectList(new QueryWrapper<Department>())) {
            Set<Long> stuSet = students.stream().filter(s -> d.getId().equals(stuDept.get(s.getId())))
                    .map(Student::getId).collect(Collectors.toSet());
            List<Ctx> dCtxs = ctxs.stream().filter(c -> c.student() != null && stuSet.contains(c.student().getId())).toList();
            List<BigDecimal> effs = dCtxs.stream().map(Ctx::effective).filter(Objects::nonNull).toList();
            BigDecimal avgScore = avg(effs);
            BigDecimal passRate = effs.isEmpty() ? null : pct(effs.stream().filter(v -> v.compareTo(SIXTY) >= 0).count(), effs.size());
            List<Long> gradedStu = dCtxs.stream().map(c -> c.student().getId()).distinct().toList();
            BigDecimal avgGpa = null;
            if (!gradedStu.isEmpty()) {
                BigDecimal sum = BigDecimal.ZERO;
                for (Long sid : gradedStu) {
                    sum = sum.add(gpaMap.getOrDefault(sid, ZERO));
                }
                avgGpa = sum.divide(BigDecimal.valueOf(gradedStu.size()), 2, RoundingMode.HALF_UP);
            }
            out.add(new DepartmentStats(d.getId(), d.getName(), stuSet.size(), dCtxs.size(), avgScore, passRate, avgGpa));
        }
        return out;
    }

    public ClassStats byClass(Long classId) {
        ClassInfo ci = classInfoMapper.selectById(classId);
        if (ci == null) {
            throw new BizException("班级不存在");
        }
        List<Ctx> ctxs = publishedCtxs();
        Map<Long, BigDecimal> gpaMap = gpaByStudent(ctxs);
        List<Student> peers = allStudents().stream().filter(s -> classId.equals(s.getClassId())).toList();
        Map<Long, List<Ctx>> ctxByStudent = ctxs.stream().filter(c -> c.student() != null)
                .collect(Collectors.groupingBy(c -> c.student().getId()));
        // 排名只看已有已发布成绩的学生，避免无成绩的 0.00 被排进榜内；studentCount 仍保留全班人数。
        List<Student> sorted = new ArrayList<>();
        for (Student s : peers) {
            if (gpaMap.containsKey(s.getId())) {
                sorted.add(s);
            }
        }
        sorted.sort((a, b) -> {
            int cmp = gpaMap.get(b.getId()).compareTo(gpaMap.get(a.getId()));
            return cmp != 0 ? cmp : a.getStudentNo().compareTo(b.getStudentNo());
        });
        List<StudentRankItem> ranking = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            Student s = sorted.get(i);
            BigDecimal gpa = gpaMap.get(s.getId());
            BigDecimal earned = earnedCreditsOf(ctxByStudent.getOrDefault(s.getId(), List.of()));
            ranking.add(new StudentRankItem(i + 1, s.getId(), s.getStudentNo(), s.getName(), gpa, earned));
        }
        List<BigDecimal> effs = ctxs.stream()
                .filter(c -> c.student() != null && classId.equals(c.student().getClassId()))
                .map(Ctx::effective).filter(Objects::nonNull).toList();
        return new ClassStats(classId, ci.getName(), peers.size(), ranking, buckets(effs));
    }

    public CourseStats courseStats(LoginUser user, Long teachingClassId) {
        TeachingClass tc = teachingClassMapper.selectById(teachingClassId);
        if (tc == null) {
            throw new BizException("教学班不存在");
        }
        if ("TEACHER".equals(user.role())) {
            Teacher t = teacherMapper.selectOne(new QueryWrapper<Teacher>().eq("user_id", user.id()));
            if (t == null) {
                throw new BizException("当前账号未绑定教师档案");
            }
            if (!t.getId().equals(tc.getTeacherId())) {
                throw new BizException(403, "无权查看他人教学班统计");
            }
        }
        Course course = courseMapper.selectById(tc.getCourseId());
        List<Ctx> ctxs = publishedCtxs().stream().filter(c -> c.tc() != null && teachingClassId.equals(c.tc().getId())).toList();
        List<BigDecimal> effs = ctxs.stream().map(Ctx::effective).filter(Objects::nonNull).toList();
        BigDecimal avgScore = avg(effs);
        BigDecimal passRate = pct(effs.stream().filter(v -> v.compareTo(SIXTY) >= 0).count(), effs.size());
        BigDecimal excellentRate = pct(effs.stream().filter(v -> v.compareTo(NINETY) >= 0).count(), effs.size());
        return new CourseStats(teachingClassId, tc.getCourseId(), course == null ? null : course.getName(),
                ctxs.size(), avgScore, passRate, excellentRate, buckets(effs));
    }

    public StudentMeStats studentMe(Long studentId) {
        Student target = studentMapper.selectById(studentId);
        if (target == null) {
            throw new BizException("学生不存在");
        }
        List<Ctx> ctxs = publishedCtxs();
        Map<Long, BigDecimal> gpaMap = gpaByStudent(ctxs);
        List<Ctx> own = ctxs.stream().filter(c -> c.student() != null && studentId.equals(c.student().getId())).toList();
        BigDecimal gpa = gpaMap.getOrDefault(studentId, ZERO);
        BigDecimal earned = earnedCreditsOf(own);
        List<Student> students = allStudents();
        Long classRank = rankWithin(students.stream().filter(s -> target.getClassId().equals(s.getClassId())).toList(), gpaMap, studentId);
        Map<Long, ClassInfo> classMap = allClasses();
        ClassInfo targetClass = classMap.get(target.getClassId());
        Long majorId = targetClass == null ? null : targetClass.getMajorId();
        Long majorRank = null;
        if (majorId != null) {
            List<Student> majorPeers = students.stream().filter(s -> {
                ClassInfo ci = classMap.get(s.getClassId());
                return ci != null && majorId.equals(ci.getMajorId());
            }).toList();
            majorRank = rankWithin(majorPeers, gpaMap, studentId);
        }
        Map<Long, Semester> semMap = semesterMapper.selectList(new QueryWrapper<Semester>())
                .stream().collect(Collectors.toMap(Semester::getId, Function.identity()));
        Map<Long, List<Ctx>> bySem = own.stream().filter(c -> c.tc() != null)
                .collect(Collectors.groupingBy(c -> c.tc().getSemesterId()));
        List<Long> semIds = new ArrayList<>(bySem.keySet());
        Collections.sort(semIds);
        List<SemesterTrend> trend = new ArrayList<>();
        for (Long sid : semIds) {
            List<GradeCalc.GpaItem> items = bySem.get(sid).stream().filter(c -> c.course() != null)
                    .map(c -> new GradeCalc.GpaItem(c.course().getId(), c.effective(), c.course().getCredit())).toList();
            Semester s = semMap.get(sid);
            trend.add(new SemesterTrend(sid, s == null ? null : s.getName(), GradeCalc.gpaOf(items)));
        }
        return new StudentMeStats(gpa, earned, classRank, majorRank, trend);
    }

    public List<SemesterTrend> semesterTrend() {
        List<Ctx> ctxs = publishedCtxs();
        Map<Long, Semester> semMap = semesterMapper.selectList(new QueryWrapper<Semester>())
                .stream().collect(Collectors.toMap(Semester::getId, Function.identity()));
        Map<Long, Map<Long, List<GradeCalc.GpaItem>>> semStudentItems = new HashMap<>();
        for (Ctx c : ctxs) {
            if (c.tc() == null || c.student() == null || c.course() == null) {
                continue;
            }
            semStudentItems.computeIfAbsent(c.tc().getSemesterId(), k -> new HashMap<>())
                    .computeIfAbsent(c.student().getId(), k -> new ArrayList<>())
                    .add(new GradeCalc.GpaItem(c.course().getId(), c.effective(), c.course().getCredit()));
        }
        // 裁定（Task10 polish）：跳过无 PUBLISHED 成绩的学期，与 studentMe 趋势同口径，
        // 避免空学期 gpa=0.00 在 Task11 趋势图被画成误导性低谷。仅遍历 semStudentItems 键（semesterId 升序）。
        List<Long> semIds = new ArrayList<>(semStudentItems.keySet());
        Collections.sort(semIds);
        List<SemesterTrend> out = new ArrayList<>();
        for (Long sid : semIds) {
            Map<Long, List<GradeCalc.GpaItem>> byStudent = semStudentItems.get(sid);
            BigDecimal sum = BigDecimal.ZERO;
            for (List<GradeCalc.GpaItem> items : byStudent.values()) {
                sum = sum.add(GradeCalc.gpaOf(items));
            }
            BigDecimal gpa = sum.divide(BigDecimal.valueOf(byStudent.size()), 2, RoundingMode.HALF_UP);
            Semester s = semMap.get(sid);
            out.add(new SemesterTrend(sid, s == null ? null : s.getName(), gpa));
        }
        return out;
    }

    /** 班级排名：该生 GPA 在同 class_info 学生中的名次（GPA 降序、同分学号升序，1 起）。 */
    public Long classRank(Long studentId) {
        Student target = studentMapper.selectById(studentId);
        if (target == null) {
            throw new BizException("学生不存在");
        }
        Map<Long, BigDecimal> gpaMap = gpaByStudent(publishedCtxs());
        List<Student> peers = allStudents().stream().filter(s -> target.getClassId().equals(s.getClassId())).toList();
        return rankWithin(peers, gpaMap, studentId);
    }

    /** 专业排名：该生 GPA 在同 major 学生中的名次。 */
    public Long majorRank(Long studentId) {
        Student target = studentMapper.selectById(studentId);
        if (target == null) {
            throw new BizException("学生不存在");
        }
        Map<Long, ClassInfo> classMap = allClasses();
        ClassInfo targetClass = classMap.get(target.getClassId());
        if (targetClass == null) {
            throw new BizException("班级不存在");
        }
        Long majorId = targetClass.getMajorId();
        Map<Long, BigDecimal> gpaMap = gpaByStudent(publishedCtxs());
        List<Student> peers = allStudents().stream().filter(s -> {
            ClassInfo ci = classMap.get(s.getClassId());
            return ci != null && majorId.equals(ci.getMajorId());
        }).toList();
        return rankWithin(peers, gpaMap, studentId);
    }
}
