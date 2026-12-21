#!/usr/bin/env node
// Task12 端到端演示脚本（设计 §15 全链路，API 级验证，可复现）。
// 用法：node scripts/e2e.mjs  （BASE 环境变量可覆盖，默认 http://127.0.0.1:8081/api）
// 前置：grade_db 3307 已导入 sql/data.sql 全量数据；临时后端 8081 运行中。
// 脚本会临时打开当前学期选课窗口（演示选课后还原为 data.sql 原值），并创建 3 个演示教学班。
import crypto from 'node:crypto';
import fs from 'node:fs';

const BASE = process.env.BASE || 'http://127.0.0.1:8081/api';
const PASSWORD = '123456';
let pass = 0, fail = 0;
const failures = [];

function check(name, cond, detail = '') {
  if (cond) { pass++; console.log('PASS  ' + name); }
  else { fail++; failures.push(name + (detail ? ' :: ' + detail : '')); console.log('FAIL  ' + name + (detail ? ' :: ' + detail : '')); }
}

async function req(method, path, { token, body, raw } = {}) {
  const headers = {};
  if (token) headers.Authorization = 'Bearer ' + token;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const res = await fetch(BASE + path, { method, headers, body: body !== undefined ? JSON.stringify(body) : undefined });
  if (raw) return { status: res.status, buf: Buffer.from(await res.arrayBuffer()), headers: res.headers };
  const text = await res.text();
  let json = null;
  try { json = JSON.parse(text); } catch {}
  return { status: res.status, json, text, ct: res.headers.get('content-type') || '' };
}

async function ok(method, path, opts = {}) {
  const r = await req(method, path, opts);
  if (r.status !== 200 || !r.json || r.json.code !== 0) {
    throw new Error(method + ' ' + path + ' -> HTTP ' + r.status + ' ' + String(r.text).slice(0, 300));
  }
  return r.json.data;
}

// 断言业务失败：HTTP 状态 + Result.code + 中文文案
async function expectBiz(name, method, path, opts, msg, httpStatus = 400) {
  const r = await req(method, path, opts);
  const got = r.json ? r.json.message : String(r.text).slice(0, 120);
  check(name, r.status === httpStatus && r.json && r.json.code === httpStatus && got === msg,
    '期望 HTTP ' + httpStatus + '「' + msg + '」，实际 HTTP ' + r.status + '「' + got + '」');
  return r;
}

async function login(username) {
  const d = await ok('POST', '/auth/login', { body: { username, password: PASSWORD } });
  return d;
}

function b64url(s) { return Buffer.from(s).toString('base64url'); }
function expiredToken() {
  const secret = 'grade-management-system-dev-secret-key-0123456789abcdef';
  const now = Math.floor(Date.now() / 1000);
  const h = b64url(JSON.stringify({ alg: 'HS384' }));
  const p = b64url(JSON.stringify({ sub: 'admin', id: 1, role: 'ADMIN', iat: now - 7200, exp: now - 3600 }));
  const sig = crypto.createHmac('sha384', secret).update(h + '.' + p).digest('base64url');
  return h + '.' + p + '.' + sig;
}

function localIso(d) {
  const p = n => String(n).padStart(2, '0');
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + 'T' + p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds());
}

const overlaps = (a, b) => a.dayOfWeek === b.dayOfWeek && a.startSection <= b.endSection && b.startSection <= a.endSection;
const isChinese = s => typeof s === 'string' && /[\u4e00-\u9fa5]/.test(s);
const noLeak = s => typeof s === 'string' && !/Exception|SQLException|stack|jdbc/i.test(s);

async function main() {
  // ---------- 1. 三角色登录 + 认证负例 ----------
  const admin = await login('admin');
  const t2 = await login('T002');
  const stu = await login('2023010102'); // 张伟，计算机学院 计科2301
  const wang = await login('2023010103'); // 王芳，同班
  check('登录 admin/T002/学生', admin.user.role === 'ADMIN' && t2.user.role === 'TEACHER' && stu.user.role === 'STUDENT',
    JSON.stringify([admin.user, t2.user, stu.user]));
  check('登录返回 token', !!admin.token && !!t2.token && !!stu.token);

  const noTok = await req('GET', '/stats/overview');
  check('无 token 401 JSON', noTok.status === 401 && noTok.json && noTok.json.code === 401 && noTok.ct.includes('json'), 'HTTP ' + noTok.status + ' ' + noTok.ct);
  const fake = await req('GET', '/stats/overview', { token: 'forged.invalid.token' });
  check('伪造 token 401 JSON', fake.status === 401 && fake.json && fake.json.code === 401, 'HTTP ' + fake.status);
  const exp = await req('GET', '/stats/overview', { token: expiredToken() });
  check('过期 token 401 JSON', exp.status === 401 && exp.json && exp.json.code === 401, 'HTTP ' + exp.status + ' ' + String(exp.text).slice(0, 120));

  // ---------- 2. 基础数据 + 概览（admin） ----------
  const ov = await ok('GET', '/stats/overview', { token: admin.token });
  check('overview 计数', ov.studentCount === 120 && ov.teacherCount === 20 && ov.courseCount === 30 && ov.teachingClassCount >= 40
    && ov.currentSemesterSelectedCount > 0 && ov.submittedGradeCount > 0 && ov.pendingAppealCount >= 5, JSON.stringify(ov));
  const totals = {};
  for (const [k, p, want] of [['departments', '/departments', 3], ['majors', '/majors', 6], ['classes', '/classes', 12],
    ['students', '/students', 120], ['teachers', '/teachers', 20], ['courses', '/courses', 30], ['semesters', '/semesters', 2]]) {
    const d = await ok('GET', p + '?page=1&size=1', { token: admin.token });
    totals[k] = d.total;
    check('基础数据 ' + k + '=' + want, d.total === want, '实际 ' + d.total);
  }
  const sems = (await ok('GET', '/semesters?page=1&size=10', { token: admin.token })).records;
  const sem2 = sems.find(s => s.isCurrent === 1);
  const origWindow = { name: sem2.name, startDate: sem2.startDate, endDate: sem2.endDate, selectionStart: sem2.selectionStart, selectionEnd: sem2.selectionEnd, isCurrent: sem2.isCurrent };
  const tcAll = (await ok('GET', '/teaching-classes?page=1&size=100', { token: admin.token })).records;
  check('教学班分页 40+', tcAll.length >= 40, '实际 ' + tcAll.length);
  const courses = (await ok('GET', '/courses?page=1&size=100', { token: admin.token })).records;
  const weightOf = Object.fromEntries(courses.map(c => [c.id, c]));

  // ---------- 3. 窗口外选课报错（O3：窗口语义，先演示再开窗） ----------
  const sem2Tc = tcAll.find(t => t.semesterId === sem2.id);
  await expectBiz('窗口外选课中文报错', 'POST', '/enrollments', { token: stu.token, body: { teachingClassId: sem2Tc.id } }, '不在选课时间窗口内');

  // ---------- 4. admin 新建教学班（3 个演示班：容量1顺序/容量1并发/时间冲突） ----------
  const zEnr = (await ok('GET', '/enrollments/my', { token: stu.token })).find(e => e.semesterId === sem2.id && e.status === 'SELECTED');
  check('张伟当前学期有选课', !!zEnr);
  const freeTeacher = [...Array(20).keys()].map(i => i + 1).find(tid =>
    !tcAll.some(t => t.semesterId === sem2.id && t.teacherId === tid && overlaps(t, zEnr)));
  const demoBase = { semesterId: sem2.id, weeks: '1-16', location: '演示楼101', status: '选课中' };
  const tcSeq = await ok('POST', '/teaching-classes', { token: admin.token, body: { ...demoBase, courseId: 7, teacherId: 3, capacity: 1, dayOfWeek: 6, startSection: 1, endSection: 2 } });
  const tcConc = await ok('POST', '/teaching-classes', { token: admin.token, body: { ...demoBase, courseId: 7, teacherId: 3, capacity: 1, dayOfWeek: 6, startSection: 3, endSection: 4 } });
  const tcConf = await ok('POST', '/teaching-classes', { token: admin.token, body: { ...demoBase, courseId: 10, teacherId: freeTeacher, capacity: 10, dayOfWeek: zEnr.dayOfWeek, startSection: zEnr.startSection, endSection: zEnr.endSection, location: '演示楼102' } });
  check('admin 新建 3 个演示教学班', !!tcSeq.id && !!tcConc.id && !!tcConf.id, JSON.stringify([tcSeq.id, tcConc.id, tcConf.id]));

  // ---------- 5. admin 审核成绩：通过 1 驳回 1 ----------
  const subs = (await ok('GET', '/grades?status=SUBMITTED&page=1&size=100', { token: admin.token })).records;
  check('存在待审核成绩', subs.length >= 2, '实际 ' + subs.length);
  const revA = await ok('POST', '/grades/' + subs[0].id + '/review', { token: admin.token, body: { approved: true } });
  check('审核通过 → PUBLISHED', revA.status === 'PUBLISHED', revA.status);
  const revB = await ok('POST', '/grades/' + subs[1].id + '/review', { token: admin.token, body: { approved: false, rejectReason: '期末卷面复核有误，请重新核对' } });
  check('审核驳回 → DRAFT+理由', revB.status === 'DRAFT' && !!revB.rejectReason, revB.status + '/' + revB.rejectReason);

  // ---------- 6. admin 处理异议：接受 1（带改分）驳回 1 ----------
  // 全量成绩映射（供改分完整性判断与后续补考/驳回展示复用）
  const gradeMap = new Map();
  for (let p = 1; p <= 16; p++) {
    const gs = (await ok('GET', '/grades?page=' + p + '&size=100', { token: admin.token })).records;
    if (!gs.length) break;
    for (const g of gs) gradeMap.set(g.id, g);
  }
  check('成绩映射覆盖 1500+', gradeMap.size >= 1500, '实际 ' + gradeMap.size);
  const complete = g => g && g.usualScore != null && g.finalScore != null && (weightOf[g.courseId].experimentWeight === 0 || g.experimentScore != null);
  const pend = (await ok('GET', '/appeals?status=PENDING&page=1&size=100', { token: admin.token })).records;
  check('存在待处理异议', pend.length >= 2, '实际 ' + pend.length);
  const pendOk = pend.find(a => complete(gradeMap.get(a.gradeId)));
  check('存在可改分的待处理异议', !!pendOk);
  const gA = gradeMap.get(pendOk.gradeId);
  const acc = await ok('POST', '/appeals/' + pendOk.id + '/admin-handle', { token: admin.token, body: { accept: true, reply: '经复核成绩合成有误，予以更正并维持申诉成立', usualScore: gA.usualScore, experimentScore: gA.experimentScore, finalScore: Math.min(100, Number(gA.finalScore) + 5) } });
  check('异议接受 → ACCEPTED', acc.status === 'ACCEPTED' && !!acc.reply, acc.status);
  const rej = await ok('POST', '/appeals/' + pend[1].id + '/admin-handle', { token: admin.token, body: { accept: false, reply: '经复核成绩无误，维持原成绩' } });
  check('异议驳回 → REJECTED', rej.status === 'REJECTED' && !!rej.reply, rej.status);

  // ---------- 7. 全校统计 + 学期趋势 ----------
  const byDept = await ok('GET', '/stats/by-department', { token: admin.token });
  check('学院统计 3 条', Array.isArray(byDept) && byDept.length === 3, JSON.stringify(byDept).slice(0, 120));
  const byClass = await ok('GET', '/stats/by-class?classId=1', { token: admin.token });
  check('班级统计非空', !!byClass);
  const trend = await ok('GET', '/stats/semester-trend', { token: admin.token });
  check('学期趋势恰 2 点且升序', trend.length === 2 && trend[0].semesterId < trend[1].semesterId, JSON.stringify(trend));

  // ---------- 8. admin 导出班级 Excel（blob 非空 + PK 魔数） ----------
  const sem1Tc = tcAll.find(t => t.semesterId !== sem2.id);
  const xls = await req('GET', '/exports/grades?teachingClassId=' + sem1Tc.id, { token: admin.token, raw: true });
  const ct = xls.headers.get('content-type') || '';
  const cd = xls.headers.get('content-disposition') || '';
  check('班级导出 xlsx', xls.status === 200 && xls.buf.length > 1000 && xls.buf[0] === 0x50 && xls.buf[1] === 0x4b
    && ct.includes('spreadsheetml') && cd.includes("filename*=UTF-8''"), 'HTTP ' + xls.status + ' bytes=' + xls.buf.length + ' ct=' + ct);
  fs.mkdirSync('tools/tmp', { recursive: true });
  fs.writeFileSync('tools/tmp/e2e-class.xlsx', xls.buf);

  // ---------- 9. 教师链路（T002）：我的班 → 录入权重合成 → 草稿 → 提交 → 分布 ----------
  const myTc = await ok('GET', '/teaching-classes/my', { token: t2.token });
  check('教师我的教学班', myTc.length > 0 && myTc.every(t => t.teacherId === t2.user.id || t.teacherId === 2), JSON.stringify(myTc.map(t => t.teacherId)));
  let draft = null, draftTc = null;
  for (const t of myTc.filter(t => t.semesterId === sem2.id)) {
    const gs = (await ok('GET', '/grades?teachingClassId=' + t.id + '&status=DRAFT&page=1&size=100', { token: t2.token })).records;
    draft = gs.find(g => g.usualScore == null) || gs[0];
    if (draft) { draftTc = t; break; }
  }
  check('教师找到草稿成绩', !!draft, 'T002 当前学期无 DRAFT 成绩');
  if (draft) {
    const w = weightOf[draft.courseId];
    const input = { usualScore: 85, experimentScore: w.experimentWeight > 0 ? 80 : null, finalScore: 78 };
    const saved = await ok('PUT', '/grades/' + draft.id, { token: t2.token, body: input });
    const sum = 85 * w.usualWeight + (w.experimentWeight > 0 ? 80 * w.experimentWeight : 0) + 78 * w.finalWeight;
    const total10 = Math.round(sum / 10);
    const expectTotal = total10 / 10;
    const expectPoint = total10 < 600 ? 0 : Math.min(total10 - 500, 500) / 100;
    check('录入权重合成 total=' + expectTotal, Number(saved.totalScore) === expectTotal && saved.status === 'DRAFT',
      '实际 total=' + saved.totalScore + ' status=' + saved.status + ' 权重=' + w.usualWeight + '/' + w.experimentWeight + '/' + w.finalWeight);
    check('绩点=(total-50)/10', Number(saved.gradePoint) === expectPoint, '实际 ' + saved.gradePoint + ' 期望 ' + expectPoint);
    const sub = await ok('POST', '/grades/' + draft.id + '/submit', { token: t2.token });
    check('提交 → SUBMITTED', sub.status === 'SUBMITTED', sub.status);
    const pub = await ok('POST', '/grades/' + draft.id + '/review', { token: admin.token, body: { approved: true } });
    check('教师提交后 admin 审核发布', pub.status === 'PUBLISHED', pub.status);
    const cs = await ok('GET', '/stats/course?teachingClassId=' + draftTc.id, { token: t2.token });
    check('班级分布图数据', cs.gradedCount > 0 && Array.isArray(cs.distribution) && cs.distribution.length > 0, JSON.stringify(cs).slice(0, 160));
  }

  // ---------- 10. admin 临时打开选课窗口（演示后还原） ----------
  const now = Date.now();
  await ok('PUT', '/semesters/' + sem2.id, { token: admin.token, body: { ...origWindow, selectionStart: localIso(new Date(now - 3600e3)), selectionEnd: localIso(new Date(now + 2 * 3600e3)) } });
  let windowOpened = true;
  try {
    // ---------- 11. 学生选课四类中文报错 ----------
    await expectBiz('重复选课报错', 'POST', '/enrollments', { token: stu.token, body: { teachingClassId: zEnr.teachingClassId } }, '已选过该教学班');
    await expectBiz('时间冲突报错', 'POST', '/enrollments', { token: stu.token, body: { teachingClassId: tcConf.id } }, '上课时间冲突');
    const avail = await ok('GET', '/teaching-classes/available', { token: stu.token });
    check('可选课堂列表带标记', avail.length > 0 && avail.every(v => 'eligible' in v && 'conflict' in v && 'full' in v));
    const ineligible = avail.find(v => !v.eligible && !v.conflict && !v.enrolled && !v.full);
    check('存在跨学院不可选课堂', !!ineligible);
    if (ineligible) await expectBiz('归属限制报错', 'POST', '/enrollments', { token: stu.token, body: { teachingClassId: ineligible.id } }, '该课程仅限开课学院学生选修');
    const seqOk = await req('POST', '/enrollments', { token: stu.token, body: { teachingClassId: tcSeq.id } });
    check('容量1班第1人成功', seqOk.status === 200 && seqOk.json && seqOk.json.code === 0, String(seqOk.text).slice(0, 160));
    await expectBiz('满员报错', 'POST', '/enrollments', { token: wang.token, body: { teachingClassId: tcSeq.id } }, '容量已满');

    // ---------- 12. 选课成功 → 退选 → 复活 ----------
    const target = avail.find(v => v.eligible && !v.conflict && !v.enrolled && !v.full && v.category === 'PUBLIC_ELECTIVE');
    check('存在可成功选修的公共选修课', !!target);
    let enrId = null;
    if (target) {
      const e1 = await ok('POST', '/enrollments', { token: stu.token, body: { teachingClassId: target.id } });
      enrId = e1.id;
      await ok('DELETE', '/enrollments/' + enrId, { token: stu.token });
      const mine = await ok('GET', '/enrollments/my', { token: stu.token });
      check('退选 → WITHDRAWN', mine.find(e => e.id === enrId)?.status === 'WITHDRAWN');
      const e2 = await ok('POST', '/enrollments', { token: stu.token, body: { teachingClassId: target.id } });
      check('再选复活同记录', e2.id === enrId && e2.status === 'SELECTED', JSON.stringify({ id: e2.id, status: e2.status }));
    }

    // ---------- 13. 课表 ----------
    const sched = await ok('GET', '/enrollments/schedule', { token: stu.token });
    let schedClean = sched.items.length > 0;
    for (let i = 0; i < sched.items.length && schedClean; i++)
      for (let j = i + 1; j < sched.items.length && schedClean; j++)
        if (overlaps(sched.items[i], sched.items[j])) schedClean = false;
    check('课表非空且无冲突', schedClean, JSON.stringify(sched).slice(0, 160));

    // ---------- 14. 成绩/GPA/排名 ----------
    const my = await ok('GET', '/grades/my', { token: stu.token });
    check('我的成绩全 PUBLISHED', my.grades.length > 0 && my.grades.every(g => g.status === 'PUBLISHED'), '共 ' + my.grades.length + ' 条');
    check('GPA>0 且排名>=1', Number(my.gpa) > 0 && my.classRank >= 1 && my.majorRank >= 1, JSON.stringify({ gpa: my.gpa, classRank: my.classRank, majorRank: my.majorRank }));
    const me = await ok('GET', '/stats/student/me', { token: stu.token });
    check('学生统计与成绩一致', Number(me.gpa) === Number(my.gpa) && me.semesterTrend.length === 2, JSON.stringify(me).slice(0, 200));

    // ---------- 15. 学生提异议 → 教师意见 → admin 驳回 ----------
    const allAppeals = (await ok('GET', '/appeals?page=1&size=100', { token: admin.token })).records;
    const appealed = new Set(allAppeals.map(a => a.gradeId));
    const g = my.grades.find(x => !appealed.has(x.id));
    check('存在可提异议的成绩', !!g);
    if (g) {
      await ok('POST', '/appeals', { token: stu.token, body: { gradeId: g.id, reason: '卷面分数与预期不符，申请复核各部分得分' } });
      const mineA = (await ok('GET', '/appeals?page=1&size=100', { token: stu.token })).records;
      const a = mineA.find(x => x.gradeId === g.id && x.status === 'PENDING');
      check('学生异议创建 PENDING', !!a);
      if (a) {
        const tcOfG = tcAll.find(t => t.id === g.teachingClassId);
        const gt = await login('T' + String(tcOfG.teacherId).padStart(3, '0'));
        await ok('POST', '/appeals/' + a.id + '/teacher-handle', { token: gt.token, body: { reject: false, text: '已复核卷面，分数合成无误，提请管理员裁定' } });
        const pend2 = (await ok('GET', '/appeals?status=PENDING&page=1&size=100', { token: admin.token })).records;
        const a2 = pend2.find(x => x.id === a.id);
        check('教师意见后仍 PENDING', !!a2 && !!a2.teacherOpinion, JSON.stringify(a2 || {}).slice(0, 160));
        const fin = await ok('POST', '/appeals/' + a.id + '/admin-handle', { token: admin.token, body: { accept: false, reply: '经复核成绩无误，维持原成绩' } });
        check('admin 驳回异议 → REJECTED', fin.status === 'REJECTED' && !!fin.reply, fin.status);
      }
    }

    // ---------- 16. 学生成绩单导出 ----------
    const tr = await req('GET', '/exports/transcript', { token: stu.token, raw: true });
    check('成绩单导出 xlsx', tr.status === 200 && tr.buf.length > 1000 && tr.buf[0] === 0x50 && tr.buf[1] === 0x4b, 'HTTP ' + tr.status + ' bytes=' + tr.buf.length);
    fs.writeFileSync('tools/tmp/e2e-transcript.xlsx', tr.buf);

    // ---------- 17. 并发抢课：容量1班 N 不同学生恰 1 成功 ----------
    const studs = (await ok('GET', '/students?page=1&size=100', { token: admin.token })).records.filter(s => s.id > 20).slice(0, 8);
    const tokens = await Promise.all(studs.map(s => login(s.studentNo).then(d => d.token)));
    const results = await Promise.all(tokens.map(tk => req('POST', '/enrollments', { token: tk, body: { teachingClassId: tcConc.id } })));
    const okCount = results.filter(r => r.status === 200 && r.json && r.json.code === 0).length;
    const fullCount = results.filter(r => r.json && r.json.code === 400 && r.json.message === '容量已满').length;
    check('并发抢课恰 1 成功', okCount === 1 && fullCount === results.length - 1, '成功 ' + okCount + ' 容量已满 ' + fullCount + ' / ' + results.length);
    const concEnr = (await ok('GET', '/enrollments?teachingClassId=' + tcConc.id + '&page=1&size=100', { token: admin.token })).records;
    check('并发后 SELECTED=1', concEnr.filter(e => e.status === 'SELECTED').length === 1, JSON.stringify(concEnr.map(e => e.status)));
  } finally {
    // ---------- 18. 还原选课窗口（O3：恢复 data.sql 原值） ----------
    if (windowOpened) {
      await ok('PUT', '/semesters/' + sem2.id, { token: admin.token, body: origWindow });
      const back = (await ok('GET', '/semesters?page=1&size=10', { token: admin.token })).records.find(s => s.id === sem2.id);
      check('选课窗口已还原', back.selectionStart === origWindow.selectionStart && back.selectionEnd === origWindow.selectionEnd, JSON.stringify({ now: back.selectionStart, orig: origWindow.selectionStart }));
      await expectBiz('还原后窗口外报错', 'POST', '/enrollments', { token: stu.token, body: { teachingClassId: tcConc.id } }, '不在选课时间窗口内');
    }
  }

  // ---------- 19. 展示补考/重修/退选/驳回既有记录 ----------
  let makeupPass = null, makeupFail = null, rejected = null;
  for (const g of gradeMap.values()) {
    if (!makeupPass && g.makeupScore != null && Number(g.makeupScore) >= 60 && g.isMakeupPassed === 1) makeupPass = g;
    if (!makeupFail && g.makeupScore != null && Number(g.makeupScore) < 60 && g.isMakeupPassed === 0) makeupFail = g;
    if (!rejected && g.status === 'DRAFT' && g.rejectReason) rejected = g;
  }
  check('补考通过记录存在', !!makeupPass, makeupPass ? 'grade#' + makeupPass.id + ' makeup=' + makeupPass.makeupScore : '未找到');
  check('补考未过记录存在', !!makeupFail, makeupFail ? 'grade#' + makeupFail.id + ' makeup=' + makeupFail.makeupScore : '未找到');
  check('被驳回成绩记录存在', !!rejected);
  let retake = null, withdrawn = null;
  for (let p = 1; p <= 16 && !(retake && withdrawn); p++) {
    const es = (await ok('GET', '/enrollments?page=' + p + '&size=100', { token: admin.token })).records;
    if (!es.length) break;
    for (const e of es) {
      if (!retake && e.isRetake === 1) retake = e;
      if (!withdrawn && e.status === 'WITHDRAWN') withdrawn = e;
    }
  }
  check('重修记录存在', !!retake, retake ? 'enrollment#' + retake.id : '未找到');
  check('退选记录存在', !!withdrawn, withdrawn ? 'enrollment#' + withdrawn.id : '未找到');

  // ---------- 20. 越权 403 中文不泄露 ----------
  const f1 = await req('GET', '/stats/overview', { token: stu.token });
  check('学生访问 overview 403 中文', f1.status === 403 && f1.json && f1.json.code === 403 && isChinese(f1.json.message) && noLeak(f1.json.message), 'HTTP ' + f1.status + ' ' + String(f1.text).slice(0, 120));
  const otherTc = tcAll.find(t => t.teacherId !== 2);
  const f2 = await req('GET', '/grades?teachingClassId=' + otherTc.id, { token: t2.token });
  check('教师查他人班 403 中文', f2.status === 403 && f2.json && f2.json.code === 403 && isChinese(f2.json.message) && noLeak(f2.json.message), 'HTTP ' + f2.status + ' ' + String(f2.text).slice(0, 120));
  const otherEnr = (await ok('GET', '/enrollments?studentId=3&page=1&size=10', { token: admin.token })).records[0];
  const f3 = await req('DELETE', '/enrollments/' + otherEnr.id, { token: stu.token });
  check('学生退他人选课 403 中文', f3.status === 403 && f3.json && f3.json.code === 403 && isChinese(f3.json.message) && noLeak(f3.json.message), 'HTTP ' + f3.status + ' ' + String(f3.text).slice(0, 120));
  const f4 = await req('POST', '/grades/' + subs[0].id + '/review', { token: t2.token, body: { approved: true } });
  check('教师审核成绩 403', f4.status === 403 && f4.json && f4.json.code === 403, 'HTTP ' + f4.status);
  const f5 = await req('GET', '/exports/grades?teachingClassId=' + sem1Tc.id, { token: stu.token, raw: true });
  let f5json = null; try { f5json = JSON.parse(f5.buf.toString('utf8')); } catch {}
  check('学生导出班级表 403', f5.status === 403 && f5json && f5json.code === 403 && isChinese(f5json.message), 'HTTP ' + f5.status);

  // ---------- 汇总 ----------
  console.log('\n===== E2E 汇总 =====');
  console.log('PASS=' + pass + ' FAIL=' + fail);
  if (failures.length) { console.log('失败项:'); failures.forEach(f => console.log('  - ' + f)); }
  process.exitCode = fail ? 1 : 0;
}

main().catch(e => { console.error('E2E 异常中断: ' + (e && e.stack || e)); process.exitCode = 2; });