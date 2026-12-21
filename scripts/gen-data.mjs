// scripts/gen-data.mjs — Task12 全量测试数据生成器（可复现：固定种子 mulberry32）。
// 运行：node scripts/gen-data.mjs  → 重写 sql/data.sql（SET FOREIGN_KEY_CHECKS=0 + TRUNCATE 全 14 表 + 按 FK 顺序 INSERT，可重复导入）。
// 规模：3学院/6专业/12班/120学生/20教师/30课程(四类齐全)/2学期/40教学班/~1500选课/全量成绩，状态全覆盖。
// 排课：每学期每教学班独占唯一 (day1-5, 2节块) 槽 → 师生同学期零冲突；day6/7 留给演示/并发测试新建班。
// 分数：镜像 GradeCalc（total=Σ分×权重/100 HALF_UP 1位；存储绩点=pointOf(total)，补考不改存储绩点）。
import fs from 'node:fs';

const SEED = 20261221;
let rs = SEED >>> 0;
function rnd() {
  rs = (rs + 0x6D2B79F5) | 0;
  let t = Math.imul(rs ^ (rs >>> 15), 1 | rs);
  t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
  return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
}
const ri = (a, b) => a + Math.floor(rnd() * (b - a + 1));
const pick = (arr) => arr[Math.floor(rnd() * arr.length)];
const pad2 = (n) => String(n).padStart(2, '0');
const HASH = '$2a$10$HLhFWXAP9STwiI3nJtTDK.nv3YeQtR5vnGPk5M4krvUByHxB3alxW'; // 123456

// ---------- 基础数据 ----------
const departments = [
  { id: 1, code: '01', name: '计算机学院' },
  { id: 2, code: '02', name: '软件学院' },
  { id: 3, code: '03', name: '数学与统计学院' },
];
// 专业全局序（学号第5-6位）：01计科 02软工 03数科 04网工 05数学 06统计
const majors = [
  { id: 1, departmentId: 1, code: '0101', name: '计算机科学与技术', short: '计科' },
  { id: 2, departmentId: 2, code: '0201', name: '软件工程', short: '软工' },
  { id: 3, departmentId: 2, code: '0202', name: '数据科学与大数据技术', short: '数科' },
  { id: 4, departmentId: 1, code: '0102', name: '网络工程', short: '网工' },
  { id: 5, departmentId: 3, code: '0301', name: '数学与应用数学', short: '数学' },
  { id: 6, departmentId: 3, code: '0302', name: '统计学', short: '统计' },
];
const classes = []; // 每专业 2023级/2024级 各1班
for (const m of majors) {
  classes.push({ id: (m.id - 1) * 2 + 1, majorId: m.id, name: m.short + '2301', grade: 2023 });
  classes.push({ id: (m.id - 1) * 2 + 2, majorId: m.id, name: m.short + '2401', grade: 2024 });
}
const SURNAMES = '王李张刘陈杨赵黄周吴徐孙马朱胡郭何高林罗郑梁谢宋唐许韩冯邓曹彭曾肖田董袁潘蒋蔡余杜叶程苏魏吕丁任沈姚卢姜崔钟谭陆汪范金石廖贾夏韦傅方白邹孟熊秦邱江尹薛闫段雷侯龙史陶黎贺顾毛郝龚邵万钱严覃武戴莫孔向汤'.split('');
const GIVENS = ['伟','芳','娜','敏','静','磊','军','洋','勇','艳','杰','娟','涛','明','超','秀英','霞','平','刚','桂英','文','辉','力','斌','宇','浩','凯','秀兰','英','华','慧','巧','美','娜','静淑','惠','珠','翠','雅','芝','玉','萍','红','娥','玲','芬','芳燕','彩','春','菊','兰','凤','洁','梅','琳','素','云','莲','真','环','雪','荣','爱','妹','霞香','月','莺','媛','艳瑞','凡','佳','嘉','琼','勤','珍','贞','莉','桂','娣','璐','娅','琦','晶','妍','茜','秋','珊','莎','锦','黛','青','倩','婷','姣','婉','娴','瑾','颖','露','瑶','怡','婵','雁','蓓','纨','仪','荷','丹','蓉','眉','君','琴','蕊','薇','菁','梦','岚','苑','婕','馨','瑗','琰','韵','融','园','艺','咏','卿','聪','澜','纯','毓','悦','昭','冰','爽','琬','茗','羽','希','宁','欣','飘','育','滢','馥','筠','柔','竹','霭','凝','晓','欢','霄','枫','芸','菲','寒','伊','亚','宜','可','姬','舒','影','荔','枝','思','丽','秀','娟英','华慧','巧美','静淑惠','珠翠雅','芝玉萍','红娥玲','芬芳燕','彩春菊','兰凤洁','梅琳素','云莲真','环雪荣','爱妹霞','香月莺','媛艳瑞','凡佳嘉','琼勤珍','贞莉桂','娣璐娅','琦晶妍','茜秋珊','莎锦黛','青倩婷','姣婉娴','瑾颖露','瑶怡婵','雁蓓纨','仪荷丹','蓉眉君','琴蕊薇','菁梦岚','苑婕馨','瑗琰韵','融园艺','咏卿聪','澜纯毓','悦昭冰','爽琬茗','羽希宁','欣飘育','滢馥筠','柔竹霭','凝晓欢','霄枫芸','菲寒伊','亚宜可','姬舒影','荔枝思','丽'].filter((s) => s.length <= 2);
const usedNames = new Set();
function genName() {
  for (let i = 0; i < 200; i++) {
    const n = pick(SURNAMES) + pick(GIVENS);
    if (!usedNames.has(n)) { usedNames.add(n); return n; }
  }
  throw new Error('name pool exhausted');
}
// 保留 baseline 既有账号姓名（学号/工号不变，密码均 123456）
const FIXED_STUDENT_NAMES = { '2023010102': '张伟', '2023010103': '王芳', '2023010104': '李娜', '2023010105': '刘强', '2023020101': '陈静', '2023020102': '杨磊' };
const FIXED_TEACHER = { 2: { name: '赵敏', title: '副教授' }, 3: { name: '孙浩', title: '讲师' } };

const students = []; // id 1..120：专业序×年级(2023,2024)×10人
const sysUsers = [{ id: 1, username: 'admin', role: 'ADMIN', realName: '系统管理员' }];
for (const m of majors) {
  for (const [ci, year] of [[1, 2023], [2, 2024]]) {
    for (let seq = 1; seq <= 10; seq++) {
      const id = (m.id - 1) * 20 + (ci - 1) * 10 + seq;
      const no = String(year) + pad2(m.id) + pad2(ci) + pad2(seq);
      const name = FIXED_STUDENT_NAMES[no] || genName();
      usedNames.add(name);
      const classId = (m.id - 1) * 2 + ci;
      students.push({ id, userId: 21 + id, studentNo: no, name, gender: rnd() < 0.5 ? '男' : '女', classId, enrollmentYear: year });
      sysUsers.push({ id: 21 + id, username: no, role: 'STUDENT', realName: name });
    }
  }
}
const TEACHER_DEPT = [1, 1, 2, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3]; // T001..T020
const TITLES = ['教授', '副教授', '讲师', '助教'];
const teachers = [];
for (let i = 1; i <= 20; i++) {
  const fixed = FIXED_TEACHER[i];
  const name = fixed ? fixed.name : genName();
  usedNames.add(name);
  teachers.push({ id: i, userId: 1 + i, teacherNo: 'T' + String(i).padStart(3, '0'), name, gender: rnd() < 0.5 ? '男' : '女', title: fixed ? fixed.title : pick(TITLES), departmentId: TEACHER_DEPT[i - 1] });
  sysUsers.push({ id: 1 + i, username: 'T' + String(i).padStart(3, '0'), role: 'TEACHER', realName: name });
}
sysUsers.sort((a, b) => a.id - b.id);

// 课程 30：公共必修6 公共选修4 专业必修13 专业选修7；权重和=100，权重0项成绩存NULL
const C = (id, code, name, category, departmentId, credit, hours, w) => ({ id, code, name, category, departmentId, credit, hours, wU: w[0], wE: w[1], wF: w[2] });
const courses = [
  C(1, 'MATH101', '高等数学', 'PUBLIC_REQUIRED', 3, 5.0, 80, [30, 0, 70]),
  C(2, 'MATH102', '线性代数', 'PUBLIC_REQUIRED', 3, 3.0, 48, [30, 0, 70]),
  C(3, 'PHYS101', '大学物理', 'PUBLIC_REQUIRED', 3, 4.0, 64, [20, 20, 60]),
  C(4, 'ENG101', '大学英语', 'PUBLIC_REQUIRED', 1, 4.0, 64, [30, 0, 70]),
  C(5, 'IDE101', '思想道德与法治', 'PUBLIC_REQUIRED', 1, 3.0, 48, [30, 0, 70]),
  C(6, 'PE101', '体育', 'PUBLIC_REQUIRED', 2, 1.0, 32, [30, 0, 70]),
  C(7, 'ART101', '音乐鉴赏', 'PUBLIC_ELECTIVE', 2, 2.0, 32, [30, 0, 70]),
  C(8, 'ART102', '美术鉴赏', 'PUBLIC_ELECTIVE', 2, 2.0, 32, [30, 0, 70]),
  C(9, 'CRE101', '创业基础', 'PUBLIC_ELECTIVE', 1, 2.0, 32, [30, 0, 70]),
  C(10, 'PSY101', '大学生心理健康', 'PUBLIC_ELECTIVE', 3, 2.0, 32, [30, 0, 70]),
  C(11, 'CS101', '数据结构', 'MAJOR_REQUIRED', 1, 4.0, 64, [20, 20, 60]),
  C(12, 'CS102', '操作系统', 'MAJOR_REQUIRED', 1, 4.0, 64, [20, 20, 60]),
  C(13, 'CS103', '计算机网络', 'MAJOR_REQUIRED', 1, 3.5, 56, [20, 20, 60]),
  C(14, 'CS104', '计算机组成原理', 'MAJOR_REQUIRED', 1, 3.5, 56, [20, 20, 60]),
  C(15, 'CS105', '数据库系统原理', 'MAJOR_REQUIRED', 1, 3.5, 56, [20, 20, 60]),
  C(16, 'SE101', '软件工程导论', 'MAJOR_REQUIRED', 2, 3.0, 48, [20, 20, 60]),
  C(17, 'SE102', '软件体系结构', 'MAJOR_REQUIRED', 2, 3.0, 48, [20, 20, 60]),
  C(18, 'SE103', '软件测试', 'MAJOR_REQUIRED', 2, 2.5, 40, [20, 20, 60]),
  C(19, 'SE104', 'Java EE 开发', 'MAJOR_REQUIRED', 2, 3.0, 48, [10, 30, 60]),
  C(20, 'SE105', 'Web 前端开发', 'MAJOR_REQUIRED', 2, 2.5, 40, [10, 30, 60]),
  C(21, 'MA101', '数学分析', 'MAJOR_REQUIRED', 3, 5.0, 80, [30, 0, 70]),
  C(22, 'MA102', '高等代数', 'MAJOR_REQUIRED', 3, 4.0, 64, [30, 0, 70]),
  C(23, 'MA103', '常微分方程', 'MAJOR_REQUIRED', 3, 3.0, 48, [30, 0, 70]),
  C(24, 'CS201', '人工智能导论', 'MAJOR_ELECTIVE', 1, 2.5, 40, [20, 20, 60]),
  C(25, 'CS202', '大数据技术', 'MAJOR_ELECTIVE', 1, 2.5, 40, [20, 20, 60]),
  C(26, 'CS203', '网络安全技术', 'MAJOR_ELECTIVE', 1, 2.0, 32, [20, 20, 60]),
  C(27, 'SE201', '移动应用开发', 'MAJOR_ELECTIVE', 2, 2.0, 32, [10, 30, 60]),
  C(28, 'SE202', '云计算', 'MAJOR_ELECTIVE', 2, 2.0, 32, [20, 20, 60]),
  C(29, 'MA201', '数学建模', 'MAJOR_ELECTIVE', 3, 2.0, 32, [30, 0, 70]),
  C(30, 'MA202', '数值分析', 'MAJOR_ELECTIVE', 3, 2.0, 32, [30, 0, 70]),
];
const courseById = Object.fromEntries(courses.map((c) => [c.id, c]));
const semesters = [
  { id: 1, name: '2025-2026学年第二学期', startDate: '2026-02-23', endDate: '2026-07-10', selectionStart: '2026-01-10 00:00:00', selectionEnd: '2026-01-20 23:59:59', isCurrent: 0 },
  { id: 2, name: '2026-2027学年第一学期', startDate: '2026-08-31', endDate: '2027-01-15', selectionStart: '2026-08-20 00:00:00', selectionEnd: '2026-09-10 23:59:59', isCurrent: 1 },
];

// ---------- 教学班（每学期唯一时段槽 → 师生零冲突） ----------
const BLOCKS = [[1, 2], [3, 4], [5, 6], [7, 8], [9, 10], [11, 12]];
const slotUsed = { 1: 0, 2: 0 };
const tcs = [];
const teacherPointer = {};
const lastTeacherOf = {};
function nextTeacher(courseId, semesterId) {
  const dept = courseById[courseId].departmentId;
  const pool = teachers.filter((t) => t.departmentId === dept);
  const key = dept + ':' + semesterId;
  teacherPointer[key] = ((teacherPointer[key] ?? -1) + 1) % pool.length;
  let t = pool[teacherPointer[key]];
  const lk = courseId + ':' + semesterId;
  if (lastTeacherOf[lk] === t.id) { teacherPointer[key] = (teacherPointer[key] + 1) % pool.length; t = pool[teacherPointer[key]]; }
  lastTeacherOf[lk] = t.id;
  return t.id;
}
const LOCATIONS = ['主楼101', '主楼203', '主楼305', '计算机楼402', '软件楼501', '数学楼201', '实验中心301', '实验中心502'];
function addTc(courseId, semesterId, studentIds, kind) {
  const s = slotUsed[semesterId]++;
  if (s >= 30) throw new Error('时段槽耗尽 sem' + semesterId);
  const day = Math.floor(s / 6) + 1;
  const [start, end] = BLOCKS[s % 6];
  const id = tcs.length + 1;
  tcs.push({ id, courseId, teacherId: nextTeacher(courseId, semesterId), semesterId, capacity: Math.max(studentIds.length + ri(5, 15), studentIds.length + 1), day, start, end, weeks: '1-16周', location: pick(LOCATIONS), status: semesterId === 1 ? '已结束' : '进行中', students: studentIds, kind });
  return id;
}
const ALL = students.map((s) => s.id);
const FIRST60 = ALL.slice(0, 60), LAST60 = ALL.slice(60);
const CS = students.filter((s) => [1, 4].includes(classMajor(s.classId))).map((s) => s.id);
function classMajor(classId) { return classes[classId - 1].majorId; }
const SE = students.filter((s) => [2, 3].includes(classMajor(s.classId))).map((s) => s.id);
const MATH = students.filter((s) => [5, 6].includes(classMajor(s.classId))).map((s) => s.id);
const seqOf = (sid) => ((sid - 1) % 10) + 1;

// 学期1（历史，已结束）：公共必修3×2班 + 三系专业各3 + 音乐鉴赏选修
addTc(1, 1, FIRST60, 'regular'); addTc(1, 1, LAST60, 'regular');
addTc(4, 1, FIRST60, 'regular'); addTc(4, 1, LAST60, 'regular');
addTc(6, 1, FIRST60, 'regular'); addTc(6, 1, LAST60, 'regular');
addTc(11, 1, CS, 'regular'); addTc(12, 1, CS, 'regular'); addTc(13, 1, CS, 'regular');
addTc(16, 1, SE, 'regular'); addTc(17, 1, SE, 'regular'); addTc(18, 1, SE, 'regular');
addTc(21, 1, MATH, 'regular'); addTc(22, 1, MATH, 'regular'); addTc(2, 1, MATH, 'regular');
addTc(7, 1, ALL.filter((id) => id % 4 === 0), 'regular');
// 学期2（当前，进行中）：公共必修2×2班 + 公共选修4 + 三系专业各3 + 系选修2
addTc(3, 2, FIRST60, 'regular'); addTc(3, 2, LAST60, 'regular');
addTc(5, 2, FIRST60, 'regular'); addTc(5, 2, LAST60, 'regular');
const electiveCourseOf = {};
for (const cid of [7, 8, 9, 10]) {
  const group = ALL.filter((id) => ((id - 1) % 4) + 7 === cid);
  electiveCourseOf[cid] = group;
  addTc(cid, 2, group, 'regular');
}
addTc(14, 2, CS, 'regular'); addTc(15, 2, CS, 'regular'); addTc(24, 2, CS, 'regular');
addTc(19, 2, SE, 'regular'); addTc(20, 2, SE, 'regular'); addTc(27, 2, SE, 'regular');
addTc(23, 2, MATH, 'regular'); addTc(29, 2, MATH, 'regular'); addTc(30, 2, MATH, 'regular');
addTc(25, 2, CS.filter((id) => seqOf(id) <= 5), 'regular');
addTc(28, 2, SE.filter((id) => seqOf(id) <= 5), 'regular');

// ---------- 选课 + 成绩 ----------
const enrollments = []; // {id, studentId, tcId, status, isRetake, selectedAt}
const grades = [];      // {id, enrollmentId, usual, exp, final, total10, point100, status, rejectReason, makeup10, makeupPassed, submittedAt, publishedAt}
const ability = {};
for (const s of students) ability[s.id] = 55 + rnd() * 40;
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
const fmtD = (base, addDays) => { const d = new Date(base.getTime() + addDays * 86400000); return d.toISOString().slice(0, 10); };
function dt(day, h, mi, se) { return day + ' ' + pad2(h) + ':' + pad2(mi) + ':' + pad2(se); }
function selectedAt(semesterId) {
  return semesterId === 1 ? dt(fmtD(new Date('2026-01-10T00:00:00Z'), ri(0, 10)), ri(8, 22), ri(0, 59), ri(0, 59))
                          : dt(fmtD(new Date('2026-08-20T00:00:00Z'), ri(0, 21)), ri(8, 22), ri(0, 59), ri(0, 59));
}
const REJECT_REASONS = ['期末卷面分核算有误，请复核后重新提交', '平时成绩登分遗漏，请补核后重新提交', '总评与分项权重不符，请检查后重新提交'];
function makeGrade(enr, tc, semesterId, forceStatus) {
  const c = courseById[tc.courseId];
  const sid = enr.studentId;
  let status = forceStatus;
  if (!status) {
    if (semesterId === 1) status = 'PUBLISHED';
    else if (tc.kind === 'retake') status = rnd() < 0.6 ? 'DRAFT' : 'SUBMITTED';
    else { const r = rnd(); status = r < 0.62 ? 'PUBLISHED' : r < 0.80 ? 'SUBMITTED' : r < 0.95 ? 'DRAFT' : 'REJECTED'; }
  }
  const rejected = status === 'REJECTED';
  const st = rejected ? 'DRAFT' : status;
  const ab = ability[sid];
  const fail = rnd() < 0.07, top = rnd() < 0.012, bottom = rnd() < 0.01;
  let usual = clamp(Math.round(ab + ri(-8, 12)), 40, 100);
  let exp = clamp(Math.round(ab + ri(-10, 12)), 40, 100);
  let fin = clamp(Math.round(ab + ri(-15, 10)), 30, 100);
  if (fail) { fin = ri(20, 55); usual = ri(45, 65); exp = ri(40, 65); }
  if (top) { fin = 100; usual = 100; exp = 100; }
  if (bottom) { fin = ri(8, 20); usual = ri(25, 40); exp = ri(20, 40); }
  if (c.wU === 0) usual = null;
  if (c.wE === 0) exp = null;
  if (c.wF === 0) fin = null;
  if (st === 'DRAFT' && !rejected && rnd() < 0.5) fin = null; // 草稿可未录全
  let total10 = null, point100 = null;
  const complete = (c.wU === 0 || usual != null) && (c.wE === 0 || exp != null) && (c.wF === 0 || fin != null);
  if (complete) {
    const ws = (usual ?? 0) * c.wU + (exp ?? 0) * c.wE + (fin ?? 0) * c.wF;
    total10 = Math.round(ws / 10); // Σ分×权重/100 → 1位小数 HALF_UP（非负整数 Math.round 即 HALF_UP）
    point100 = total10 < 600 ? 0 : Math.min(total10 - 500, 500); // (total-50)/10 上限5.0，2位
    if (!fail && !bottom && total10 < 600) {
      // 非指定不及格保底及格：抬期末分使 total≥60，不及格率控制在约8%（含极端低分）
      if (c.wF > 0) fin = clamp(Math.ceil((6000 - ((usual ?? 0) * c.wU + (exp ?? 0) * c.wE)) / c.wF), 0, 100);
      else if (c.wU > 0) usual = clamp(Math.ceil((6000 - (fin ?? 0) * c.wF) / c.wU), 0, 100);
      const ws2 = (usual ?? 0) * c.wU + (exp ?? 0) * c.wE + (fin ?? 0) * c.wF;
      total10 = Math.round(ws2 / 10);
      point100 = total10 < 600 ? 0 : Math.min(total10 - 500, 500);
    }
  }
  let makeup10 = null, makeupPassed = null;
  if (st === 'PUBLISHED' && total10 != null && total10 < 600 && rnd() < 0.6) {
    makeup10 = rnd() < 0.55 ? ri(60, 85) * 10 : ri(30, 59) * 10;
    makeupPassed = makeup10 >= 600 ? 1 : 0;
  }
  const g = {
    id: grades.length + 1, enrollmentId: enr.id, usual, exp, final: fin, total10, point100,
    status: st, rejectReason: rejected ? pick(REJECT_REASONS) : null, makeup10, makeupPassed,
    submittedAt: null, publishedAt: null,
  };
  if (st === 'SUBMITTED' || st === 'PUBLISHED') {
    g.submittedAt = semesterId === 1 ? dt(fmtD(new Date('2026-06-20T00:00:00Z'), ri(0, 15)), ri(8, 20), ri(0, 59), 0)
                                     : dt(fmtD(new Date('2026-12-10T00:00:00Z'), ri(0, 10)), ri(8, 20), ri(0, 59), 0);
  }
  if (st === 'PUBLISHED') {
    g.publishedAt = semesterId === 1 ? dt(fmtD(new Date('2026-07-06T00:00:00Z'), ri(0, 6)), ri(9, 18), ri(0, 59), 0)
                                     : dt(fmtD(new Date('2026-12-20T00:00:00Z'), ri(0, 1)), ri(9, 18), ri(0, 59), 0);
  }
  grades.push(g);
  return g;
}
// 学期1 全部选课+成绩
for (const tc of tcs.filter((t) => t.semesterId === 1)) {
  for (const sid of tc.students) {
    const enr = { id: enrollments.length + 1, studentId: sid, tcId: tc.id, status: 'SELECTED', isRetake: 0, selectedAt: selectedAt(1) };
    enrollments.push(enr);
    makeGrade(enr, tc, 1);
  }
}
// 学期1 不及格且补考未过/无补考 → 学期2 重修班（同 course_id，is_retake=1）
const failedNoPass = new Map(); // studentId -> Set(courseId)
for (const g of grades) {
  if (g.status !== 'PUBLISHED' || g.total10 == null || g.total10 >= 600) continue;
  if (g.makeup10 != null && g.makeup10 >= 600) continue;
  const enr = enrollments[g.enrollmentId - 1];
  const tc = tcs[enr.tcId - 1];
  if (!failedNoPass.has(enr.studentId)) failedNoPass.set(enr.studentId, new Set());
  failedNoPass.get(enr.studentId).add(tc.courseId);
}
const retakeCourses = [1, 4, 11, 16, 21]; // 高数/英语/数据结构/软工导论/数学分析
for (const cid of retakeCourses) {
  const sids = ALL.filter((sid) => failedNoPass.get(sid)?.has(cid));
  const tcId = addTc(cid, 2, sids, 'retake');
  const tc = tcs[tcId - 1];
  for (const sid of sids) {
    const enr = { id: enrollments.length + 1, studentId: sid, tcId: tc.id, status: 'SELECTED', isRetake: 1, selectedAt: selectedAt(2) };
    enrollments.push(enr);
    makeGrade(enr, tc, 2);
  }
}
// 学期2 常规选课+成绩（学号2023010102 张伟=student id2 强制 PUBLISHED，保证演示账号两学期趋势/排名有数据）
for (const tc of tcs.filter((t) => t.semesterId === 2 && t.kind === 'regular')) {
  for (const sid of tc.students) {
    const enr = { id: enrollments.length + 1, studentId: sid, tcId: tc.id, status: 'SELECTED', isRetake: 0, selectedAt: selectedAt(2) };
    enrollments.push(enr);
    makeGrade(enr, tc, 2, sid === 2 ? 'PUBLISHED' : undefined);
  }
}
// 退选22条（学期2公共选修，WITHDRAWN 无成绩行）
let withdrawn = 0;
for (const enr of enrollments) {
  if (withdrawn >= 22) break;
  const tc = tcs[enr.tcId - 1];
  if (tc.semesterId === 2 && [7, 8, 9, 10].includes(tc.courseId) && enr.studentId % 5 === 0 && enr.status === 'SELECTED') {
    enr.status = 'WITHDRAWN';
    const gi = grades.findIndex((g) => g.enrollmentId === enr.id);
    if (gi >= 0) grades.splice(gi, 1);
    withdrawn++;
  }
}
grades.forEach((g, i) => { g.id = i + 1; }); // 删行后重排 id
const gradeByEnr = new Map(grades.map((g) => [g.enrollmentId, g]));

// ---------- 异议（PENDING/ACCEPTED/REJECTED）+ 改分留痕 ----------
const changeLogs = [];
const appeals = [];
const fmtScore = (v) => v == null ? null : v + '.0';
const fmtTotal = (t) => t == null ? null : Math.floor(t / 10) + '.' + (t % 10);
const fmtPoint = (p) => p == null ? null : Math.floor(p / 100) + '.' + pad2(p % 100);
function logChange(g, field, oldV, newV, reason, at) {
  changeLogs.push({ id: changeLogs.length + 1, gradeId: g.id, operatorId: 1, field, oldValue: oldV, newValue: newV, reason, createdAt: at });
}
function applyChange(g, bump, reason, at) {
  const c = courseById[tcs[enrollments[g.enrollmentId - 1].tcId - 1].courseId];
  const old = { u: g.usual, e: g.exp, f: g.final, t: g.total10, p: g.point100 };
  if (c.wU > 0 && g.usual != null) g.usual = clamp(g.usual + bump, 0, 100);
  if (c.wE > 0 && g.exp != null) g.exp = clamp(g.exp + bump, 0, 100);
  if (c.wF > 0 && g.final != null) g.final = clamp(g.final + bump + 2, 0, 100);
  const ws = (g.usual ?? 0) * c.wU + (g.exp ?? 0) * c.wE + (g.final ?? 0) * c.wF;
  g.total10 = Math.round(ws / 10);
  g.point100 = g.total10 < 600 ? 0 : Math.min(g.total10 - 500, 500);
  if (old.u !== g.usual) logChange(g, 'usual_score', fmtScore(old.u), fmtScore(g.usual), reason, at);
  if (old.e !== g.exp) logChange(g, 'experiment_score', fmtScore(old.e), fmtScore(g.exp), reason, at);
  if (old.f !== g.final) logChange(g, 'final_score', fmtScore(old.f), fmtScore(g.final), reason, at);
  if (old.t !== g.total10) logChange(g, 'total_score', fmtTotal(old.t), fmtTotal(g.total10), reason, at);
  if (old.p !== g.point100) logChange(g, 'grade_point', fmtPoint(old.p), fmtPoint(g.point100), reason, at);
}
const borderline = grades.filter((g) => g.status === 'PUBLISHED' && g.total10 != null && g.total10 >= 500 && g.total10 <= 820);
if (borderline.length < 17) throw new Error('borderline 成绩不足');
const chosen = borderline.slice(0, 17);
const teacherUserOf = (g) => teachers[tcs[enrollments[g.enrollmentId - 1].tcId - 1].teacherId - 1].userId;
for (let i = 0; i < 14; i++) {
  const g = chosen[i];
  const enr = enrollments[g.enrollmentId - 1];
  const created = dt(fmtD(new Date(g.publishedAt.slice(0, 10) + 'T00:00:00Z'), ri(1, 5)), ri(9, 20), ri(0, 59), 0);
  const a = { id: appeals.length + 1, gradeId: g.id, studentId: enr.studentId, reason: '对总评成绩有疑问，申请复核卷面与平时分。', status: 'PENDING', teacherOpinion: null, reply: null, handlerId: null, createdAt: created, handledAt: null };
  if (i < 5) {
    if (i < 3) a.teacherOpinion = '已复核卷面，登分确有出入，建议教务修正。';
  } else if (i < 9) {
    a.status = 'ACCEPTED';
    a.reply = '复核确认登分有误，已修正成绩，请查看。';
    a.handlerId = 1;
    a.handledAt = dt(fmtD(new Date(created.slice(0, 10) + 'T00:00:00Z'), ri(1, 3)), ri(9, 18), ri(0, 59), 0);
    applyChange(g, ri(3, 8), '异议成立：复核卷面后修正登分错误', a.handledAt);
  } else {
    a.status = 'REJECTED';
    a.reply = '经复核，评分无误，维持原成绩。';
    a.handlerId = i < 12 ? teacherUserOf(g) : 1;
    a.handledAt = dt(fmtD(new Date(created.slice(0, 10) + 'T00:00:00Z'), ri(1, 3)), ri(9, 18), ri(0, 59), 0);
  }
  appeals.push(a);
}
// 另有3条无关联异议的教务改分留痕
for (const g of chosen.slice(14, 17)) {
  applyChange(g, ri(2, 5), '录入笔误更正', dt('2026-12-21', ri(9, 18), ri(0, 59), 0));
}

// ---------- 操作日志（样例） ----------
const opLogs = [];
const OP_SAMPLES = [
  [1, '教学班管理', '新建教学班', '新建教学班并设置容量与时段'],
  [1, '成绩审核', '审核通过', '审核通过教学班成绩'],
  [1, '成绩审核', '审核驳回', '驳回成绩并要求复核'],
  [1, '数据导出', '导出班级成绩', '导出班级成绩 Excel'],
  [1, '异议处理', '认可异议', '认可异议并联动改分'],
  [1, '基础数据', '新建学生', '批量导入学生档案'],
  [3, '成绩录入', '提交成绩', '提交教学班成绩'],
  [3, '成绩录入', '录入补考', '登记补考成绩'],
  [22, '选课', '选课', '学生选课成功'],
  [22, '选课', '退选', '学生退选'],
  [22, '成绩异议', '提出异议', '学生对已发布成绩提出异议'],
  [1, '统计查询', '全校统计', '查看全校成绩统计'],
];
OP_SAMPLES.forEach(([op, mod, act, det], i) => {
  opLogs.push({ id: i + 1, operatorId: op, module: mod, action: act, detail: det, ip: '127.0.0.1', createdAt: dt('2026-12-21', 9 + (i % 9), ri(0, 59), ri(0, 59)) });
});

// ---------- 自检（违反即抛错，不产出坏数据） ----------
function assert(cond, msg) { if (!cond) throw new Error('自检失败: ' + msg); }
assert(students.length === 120 && teachers.length === 20 && courses.length === 30, '基础规模');
assert(departments.length === 3 && majors.length === 6 && classes.length === 12 && semesters.length === 2, '组织规模');
assert(tcs.length === 40, '教学班数=' + tcs.length);
for (const c of courses) assert(c.wU + c.wE + c.wF === 100, '权重和 ' + c.code);
const pairSet = new Set();
for (const e of enrollments) {
  const k = e.studentId + ':' + e.tcId;
  assert(!pairSet.has(k), '选课对重复 ' + k); pairSet.add(k);
}
const overlaps = (a, b) => a.day === b.day && a.start <= b.end && b.start <= a.end;
for (const sem of [1, 2]) {
  const semTcs = tcs.filter((t) => t.semesterId === sem);
  for (let i = 0; i < semTcs.length; i++) for (let j = i + 1; j < semTcs.length; j++)
    assert(!overlaps(semTcs[i], semTcs[j]), '时段槽冲突 sem' + sem);
  for (const s of students) {
    const mine = enrollments.filter((e) => e.studentId === s.id && e.status === 'SELECTED').map((e) => tcs[e.tcId - 1]).filter((t) => t.semesterId === sem);
    for (let i = 0; i < mine.length; i++) for (let j = i + 1; j < mine.length; j++)
      assert(!overlaps(mine[i], mine[j]), '学生冲突 s' + s.id + ' sem' + sem);
  }
}
for (const tc of tcs) {
  const sel = enrollments.filter((e) => e.tcId === tc.id && e.status === 'SELECTED').length;
  assert(sel <= 100, 'M4 超100 tc' + tc.id);
  assert(sel <= tc.capacity, '容量不足 tc' + tc.id);
  const c = courseById[tc.courseId];
  if (!c.category.startsWith('PUBLIC_')) {
    for (const sid of tc.students) {
      const st = students[sid - 1];
      const dept = majors[classes[st.classId - 1].majorId - 1].departmentId;
      assert(dept === c.departmentId, '归属限制 tc' + tc.id + ' s' + sid);
    }
  }
}
for (const e of enrollments) {
  const g = gradeByEnr.get(e.id);
  if (e.status === 'SELECTED') assert(g, 'SELECTED 缺成绩 e' + e.id);
  else assert(!g, 'WITHDRAWN 有成绩 e' + e.id);
}
for (const g of grades) {
  if (g.makeup10 != null) assert((g.makeup10 >= 600) === (g.makeupPassed === 1), '补考不变式 g' + g.id);
  else assert(g.makeupPassed == null, '补考flag空值 g' + g.id);
  if (g.makeup10 != null) assert(g.status === 'PUBLISHED' && g.total10 < 600, '补考资格 g' + g.id);
}
for (const sem of [1, 2]) {
  const n = grades.filter((g) => g.status === 'PUBLISHED' && tcs[enrollments[g.enrollmentId - 1].tcId - 1].semesterId === sem).length;
  assert(n > 0, '学期' + sem + '无PUBLISHED（trend需2点）');
}
const cnt = (f) => grades.filter(f).length;
assert(cnt((g) => g.status === 'DRAFT' && !g.rejectReason) > 0, '缺DRAFT');
assert(cnt((g) => g.status === 'SUBMITTED') > 0, '缺SUBMITTED');
assert(cnt((g) => g.status === 'PUBLISHED') > 0, '缺PUBLISHED');
assert(cnt((g) => g.rejectReason) > 0, '缺驳回');
assert(cnt((g) => g.makeupPassed === 1) > 0, '缺补考通过');
assert(cnt((g) => g.makeupPassed === 0) > 0, '缺补考未过');
assert(enrollments.some((e) => e.isRetake === 1), '缺重修');
assert(withdrawn > 0, '缺退选');
for (const st of ['PENDING', 'ACCEPTED', 'REJECTED']) assert(appeals.some((a) => a.status === st), '缺异议' + st);
assert(appeals.some((a) => a.status === 'PENDING' && a.teacherOpinion), '缺教师意见PENDING');
const failCnt = cnt((g) => g.total10 != null && g.total10 < 600);
const completeCnt = cnt((g) => g.total10 != null);

// ---------- SQL 输出 ----------
const q = (v) => v == null ? 'NULL' : "'" + String(v).replace(/'/g, "''") + "'";
const n = (v) => v == null ? 'NULL' : String(v);
const dec1 = (v) => v == null ? 'NULL' : Math.floor(v / 10) + '.' + (v % 10);
const dec2 = (v) => v == null ? 'NULL' : Math.floor(v / 100) + '.' + pad2(v % 100);
const out = [];
out.push('-- sql/data.sql 由 scripts/gen-data.mjs 生成（种子 ' + SEED + '），请勿手改；重新生成：node scripts/gen-data.mjs');
out.push('-- 可重复导入：先关外键检查并 TRUNCATE 全 14 表，再按 FK 顺序 INSERT。所有账号密码 123456。');
out.push('SET NAMES utf8mb4;');
out.push('SET FOREIGN_KEY_CHECKS = 0;');
const TABLES = ['sys_operation_log', 'grade_appeal', 'grade_change_log', 'grade', 'enrollment', 'teaching_class', 'semester', 'course', 'teacher', 'student', 'class_info', 'major', 'department', 'sys_user'];
for (const t of TABLES) out.push('TRUNCATE TABLE ' + t + ';');
function insert(table, cols, rows, fmt) {
  if (!rows.length) return;
  out.push('INSERT INTO ' + table + ' (' + cols.join(', ') + ') VALUES');
  const B = 200;
  for (let i = 0; i < rows.length; i += B) {
    const chunk = rows.slice(i, i + B).map((r) => '(' + fmt(r).join(', ') + ')');
    out.push(chunk.join(',\n') + (i + B < rows.length ? ',' : ';'));
  }
}
insert('sys_user', ['id', 'username', 'password', 'role', 'real_name', 'status'], sysUsers, (u) => [n(u.id), q(u.username), q(HASH), q(u.role), q(u.realName), '1']);
insert('department', ['id', 'code', 'name'], departments, (d) => [n(d.id), q(d.code), q(d.name)]);
insert('major', ['id', 'department_id', 'code', 'name', 'duration'], majors, (m) => [n(m.id), n(m.departmentId), q(m.code), q(m.name), '4']);
insert('class_info', ['id', 'major_id', 'name', 'grade'], classes, (c) => [n(c.id), n(c.majorId), q(c.name), n(c.grade)]);
insert('student', ['id', 'user_id', 'student_no', 'name', 'gender', 'class_id', 'enrollment_year', 'status'], students, (s) => [n(s.id), n(s.userId), q(s.studentNo), q(s.name), q(s.gender), n(s.classId), n(s.enrollmentYear), q('在读')]);
insert('teacher', ['id', 'user_id', 'teacher_no', 'name', 'gender', 'title', 'department_id'], teachers, (t) => [n(t.id), n(t.userId), q(t.teacherNo), q(t.name), q(t.gender), q(t.title), n(t.departmentId)]);
insert('course', ['id', 'code', 'name', 'credit', 'hours', 'category', 'department_id', 'usual_weight', 'experiment_weight', 'final_weight'], courses, (c) => [n(c.id), q(c.code), q(c.name), c.credit.toFixed(1), n(c.hours), q(c.category), n(c.departmentId), n(c.wU), n(c.wE), n(c.wF)]);
insert('semester', ['id', 'name', 'start_date', 'end_date', 'selection_start', 'selection_end', 'is_current'], semesters, (s) => [n(s.id), q(s.name), q(s.startDate), q(s.endDate), q(s.selectionStart), q(s.selectionEnd), n(s.isCurrent)]);
insert('teaching_class', ['id', 'course_id', 'teacher_id', 'semester_id', 'capacity', 'day_of_week', 'start_section', 'end_section', 'weeks', 'location', 'status'], tcs, (t) => [n(t.id), n(t.courseId), n(t.teacherId), n(t.semesterId), n(t.capacity), n(t.day), n(t.start), n(t.end), q(t.weeks), q(t.location), q(t.status)]);
insert('enrollment', ['id', 'student_id', 'teaching_class_id', 'status', 'is_retake', 'selected_at'], enrollments, (e) => [n(e.id), n(e.studentId), n(e.tcId), q(e.status), n(e.isRetake), q(e.selectedAt)]);
insert('grade', ['id', 'enrollment_id', 'usual_score', 'experiment_score', 'final_score', 'total_score', 'grade_point', 'status', 'reject_reason', 'makeup_score', 'is_makeup_passed', 'submitted_at', 'published_at'], grades, (g) => [n(g.id), n(g.enrollmentId), dec1(g.usual == null ? null : g.usual * 10), dec1(g.exp == null ? null : g.exp * 10), dec1(g.final == null ? null : g.final * 10), dec1(g.total10), dec2(g.point100), q(g.status), q(g.rejectReason), dec1(g.makeup10), n(g.makeupPassed), q(g.submittedAt), q(g.publishedAt)]);
insert('grade_change_log', ['id', 'grade_id', 'operator_id', 'field', 'old_value', 'new_value', 'reason', 'created_at'], changeLogs, (l) => [n(l.id), n(l.gradeId), n(l.operatorId), q(l.field), q(l.oldValue), q(l.newValue), q(l.reason), q(l.createdAt)]);
insert('grade_appeal', ['id', 'grade_id', 'student_id', 'reason', 'status', 'teacher_opinion', 'reply', 'handler_id', 'created_at', 'handled_at'], appeals, (a) => [n(a.id), n(a.gradeId), n(a.studentId), q(a.reason), q(a.status), q(a.teacherOpinion), q(a.reply), n(a.handlerId), q(a.createdAt), q(a.handledAt)]);
insert('sys_operation_log', ['id', 'operator_id', 'module', 'action', 'detail', 'ip', 'created_at'], opLogs, (l) => [n(l.id), n(l.operatorId), q(l.module), q(l.action), q(l.detail), q(l.ip), q(l.createdAt)]);
out.push('SET FOREIGN_KEY_CHECKS = 1;');
const sql = out.join('\n') + '\n';
const target = new URL('../sql/data.sql', import.meta.url);
fs.writeFileSync(target, sql, 'utf8');

// ---------- 摘要 ----------
const selected = enrollments.filter((e) => e.status === 'SELECTED').length;
const summary = {
  seed: SEED, tables: { sys_user: sysUsers.length, department: 3, major: 6, class_info: 12, student: 120, teacher: 20, course: 30, semester: 2, teaching_class: tcs.length, enrollment: enrollments.length, grade: grades.length, grade_change_log: changeLogs.length, grade_appeal: appeals.length, sys_operation_log: opLogs.length },
  enrollment: { SELECTED: selected, WITHDRAWN: withdrawn, retake: enrollments.filter((e) => e.isRetake === 1).length },
  gradeStatus: { DRAFT: cnt((g) => g.status === 'DRAFT' && !g.rejectReason), SUBMITTED: cnt((g) => g.status === 'SUBMITTED'), PUBLISHED: cnt((g) => g.status === 'PUBLISHED'), rejected: cnt((g) => g.rejectReason != null) },
  makeup: { passed: cnt((g) => g.makeupPassed === 1), failed: cnt((g) => g.makeupPassed === 0) },
  failRate: (failCnt / completeCnt * 100).toFixed(1) + '% (' + failCnt + '/' + completeCnt + ')',
  extremes: { full100: cnt((g) => g.total10 === 1000), below20: cnt((g) => g.total10 != null && g.total10 < 200) },
  appeals: { PENDING: appeals.filter((a) => a.status === 'PENDING').length, ACCEPTED: appeals.filter((a) => a.status === 'ACCEPTED').length, REJECTED: appeals.filter((a) => a.status === 'REJECTED').length },
  maxSelectedPerTc: Math.max(...tcs.map((t) => enrollments.filter((e) => e.tcId === t.id && e.status === 'SELECTED').length)),
  sqlBytes: sql.length,
};
console.log(JSON.stringify(summary, null, 2));
