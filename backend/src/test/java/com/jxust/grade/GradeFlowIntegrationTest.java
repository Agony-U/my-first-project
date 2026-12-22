package com.jxust.grade;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 成绩全流程集成测试（需 dev MySQL grade_db，SPRING_DATASOURCE_URL 覆盖 3307）：
 * 选课自动建 DRAFT → 教师录草稿 → 学生不可见 → 提交 → 教务驳回(DRAFT+理由) → 重录提交 → 通过(PUBLISHED)
 * → 学生可见+GPA → 教师改分越权403 → 异议(重复拒绝/教师认可仍PENDING/教务认可联动改分ACCEPTED+逐字段留痕)
 * → 教务直接改分留痕 → 补考资格校验+不变式(makeup_score>=60⟺is_makeup_passed=1)+effective60/绩点1.0
 * → 同课重修GPA取最高 → 教师驳回异议REJECTED → @Log 真实 AOP 写 sys_operation_log。
 * 夹具自建自清，finally 按外键顺序清理，跑后 dev DB 残留 0。
 */
@SpringBootTest
@AutoConfigureMockMvc
class GradeFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String login(String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.data.token");
    }

    private long create(String path, String token, String json) throws Exception {
        String body = mockMvc.perform(post(path)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private String postJson(String path, String token, String json) throws Exception {
        return mockMvc.perform(post(path)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String putJson(String path, String token, String json) throws Exception {
        return mockMvc.perform(put(path)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private void expectBiz(String body, int code, String message) {
        assertThat(((Number) JsonPath.read(body, "$.code")).intValue()).isEqualTo(code);
        assertThat((String) JsonPath.read(body, "$.message")).isEqualTo(message);
    }

    private double num(String body, String path) {
        return ((Number) JsonPath.read(body, path)).doubleValue();
    }

    private String tcJson(long courseId, long teacherId, long semesterId, int day) {
        return "{\"courseId\":" + courseId + ",\"teacherId\":" + teacherId
                + ",\"semesterId\":" + semesterId + ",\"capacity\":30"
                + ",\"dayOfWeek\":" + day + ",\"startSection\":1,\"endSection\":2"
                + ",\"weeks\":\"1-16周\",\"location\":\"B201\",\"status\":\"选课中\"}";
    }

    @Test
    void gradeFullChain() throws Exception {
        String suffix = String.valueOf(System.currentTimeMillis() % 100_000_000L);
        String admin = login("admin", "123456");
        String teacher = login("T002", "123456");
        long adminUserId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username='admin'", Long.class);
        long teacherId = jdbc.queryForObject("SELECT id FROM teacher WHERE teacher_no='T002'", Long.class);
        long semesterId = jdbc.queryForObject("SELECT id FROM semester WHERE is_current = 1 LIMIT 1", Long.class);
        String origStart = jdbc.queryForObject("SELECT DATE_FORMAT(selection_start,'%Y-%m-%d %H:%i:%s') FROM semester WHERE id=" + semesterId, String.class);
        String origEnd = jdbc.queryForObject("SELECT DATE_FORMAT(selection_end,'%Y-%m-%d %H:%i:%s') FROM semester WHERE id=" + semesterId, String.class);
        long logBefore = jdbc.queryForObject("SELECT COALESCE(MAX(id),0) FROM sys_operation_log", Long.class);

        long deptId = -1, majorId = -1, classId = -1, studentId = -1, courseId = -1;
        List<Long> tcIds = new ArrayList<>();
        String studentNo = "SG" + suffix;
        jdbc.update("UPDATE semester SET selection_start = NOW() - INTERVAL 1 DAY, selection_end = NOW() + INTERVAL 1 DAY WHERE id = " + semesterId);
        try {
            deptId = create("/api/departments", admin, "{\"code\":\"DG" + suffix + "\",\"name\":\"成绩学院" + suffix + "\"}");
            majorId = create("/api/majors", admin, "{\"departmentId\":" + deptId + ",\"code\":\"MG" + suffix + "\",\"name\":\"成绩专业\",\"duration\":4}");
            classId = create("/api/classes", admin, "{\"majorId\":" + majorId + ",\"name\":\"成绩班" + suffix + "\",\"grade\":2023}");
            studentId = create("/api/students", admin, "{\"studentNo\":\"" + studentNo + "\",\"name\":\"成绩学生\",\"gender\":\"男\",\"classId\":" + classId + ",\"enrollmentYear\":2023}");
            courseId = create("/api/courses", admin, "{\"code\":\"CG" + suffix + "\",\"name\":\"成绩课程\",\"credit\":3.0,\"hours\":48,\"category\":\"PUBLIC_REQUIRED\",\"departmentId\":" + deptId + ",\"usualWeight\":20,\"experimentWeight\":20,\"finalWeight\":60}");
            long tc1 = create("/api/teaching-classes", admin, tcJson(courseId, teacherId, semesterId, 1));
            tcIds.add(tc1);
            long tc2 = create("/api/teaching-classes", admin, tcJson(courseId, teacherId, semesterId, 2));
            tcIds.add(tc2);
            String student = login(studentNo, "123456");

            // 选课自动创建 DRAFT 成绩（两个教学班，同课程用于重修 GPA 取最高）
            long enr1 = ((Number) JsonPath.read(postJson("/api/enrollments", student, "{\"teachingClassId\":" + tc1 + "}"), "$.data.id")).longValue();
            long enr2 = ((Number) JsonPath.read(postJson("/api/enrollments", student, "{\"teachingClassId\":" + tc2 + "}"), "$.data.id")).longValue();
            long grade1 = jdbc.queryForObject("SELECT id FROM grade WHERE enrollment_id=" + enr1, Long.class);
            long grade2 = jdbc.queryForObject("SELECT id FROM grade WHERE enrollment_id=" + enr2, Long.class);
            assertThat(jdbc.queryForObject("SELECT status FROM grade WHERE id=" + grade1, String.class)).isEqualTo("DRAFT");

            // 教师录草稿：80/90/85 → 85.0；学生此时不可见
            String draftBody = putJson("/api/grades/" + grade1, teacher, "{\"usualScore\":80,\"experimentScore\":90,\"finalScore\":85}");
            assertThat(num(draftBody, "$.code")).isZero();
            assertThat(num(draftBody, "$.data.totalScore")).isEqualTo(85.0);
            assertThat(num(draftBody, "$.data.gradePoint")).isEqualTo(3.50);
            String myBody = mockMvc.perform(get("/api/grades/my").header("Authorization", "Bearer " + student))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat((List<?>) JsonPath.read(myBody, "$.data.grades")).isEmpty();

            // 提交 → 教务驳回 → DRAFT + reject_reason
            String submitBody = postJson("/api/grades/" + grade1 + "/submit", teacher, "");
            assertThat((String) JsonPath.read(submitBody, "$.data.status")).isEqualTo("SUBMITTED");
            expectBiz(postJson("/api/grades/" + grade1 + "/review", admin, "{\"approved\":false,\"rejectReason\":\"期末卷面复核有误\"}"), 0, "成功");
            assertThat(jdbc.queryForObject("SELECT status FROM grade WHERE id=" + grade1, String.class)).isEqualTo("DRAFT");
            assertThat(jdbc.queryForObject("SELECT reject_reason FROM grade WHERE id=" + grade1, String.class)).isEqualTo("期末卷面复核有误");

            // 修复轮 Important#1：学生缺省列表仅见 PUBLISHED —— DRAFT 与内部驳回理由不得泄露
            String studentListBody = mockMvc.perform(get("/api/grades").header("Authorization", "Bearer " + student))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(num(studentListBody, "$.code")).isZero();
            assertThat(num(studentListBody, "$.data.total")).isZero();
            // 显式请求 DRAFT 也被忽略（强制 PUBLISHED 闸门）
            String draftListBody = mockMvc.perform(get("/api/grades").param("status", "DRAFT")
                            .header("Authorization", "Bearer " + student))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(num(draftListBody, "$.data.total")).isZero();

            // 重录 80/90/88 → 86.8 → 提交 → 通过 → PUBLISHED，学生可见 + GPA
            putJson("/api/grades/" + grade1, teacher, "{\"usualScore\":80,\"experimentScore\":90,\"finalScore\":88}");
            postJson("/api/grades/" + grade1 + "/submit", teacher, "");
            String pubBody = postJson("/api/grades/" + grade1 + "/review", admin, "{\"approved\":true}");
            assertThat((String) JsonPath.read(pubBody, "$.data.status")).isEqualTo("PUBLISHED");
            assertThat(jdbc.queryForObject("SELECT published_at FROM grade WHERE id=" + grade1, java.sql.Timestamp.class)).isNotNull();
            myBody = mockMvc.perform(get("/api/grades/my").header("Authorization", "Bearer " + student))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat((List<?>) JsonPath.read(myBody, "$.data.grades")).hasSize(1);
            assertThat(num(myBody, "$.data.grades[0].totalScore")).isEqualTo(86.8);
            assertThat(num(myBody, "$.data.gpa")).isEqualTo(3.68);
            assertThat(num(myBody, "$.data.classRank")).isEqualTo(1); // Task10 真实排名：该班仅此生 → 第1

            // 教师改已发布成绩 → 403；学生录入 → 403（角色守卫）
            expectBiz(postJson("/api/grades/" + grade1 + "/change", teacher, "{\"usualScore\":99,\"experimentScore\":99,\"finalScore\":99,\"reason\":\"越权改分\"}"), 403, "无权限访问");
            expectBiz(putJson("/api/grades/" + grade1, student, "{\"usualScore\":100,\"experimentScore\":100,\"finalScore\":100}"), 403, "无权限访问");

            // 异议：创建 PENDING；重复拒绝；教师认可仍 PENDING；教务认可联动改分 ACCEPTED + 留痕
            long appeal1 = ((Number) JsonPath.read(postJson("/api/appeals", student, "{\"gradeId\":" + grade1 + ",\"reason\":\"期末分数疑似登错\"}"), "$.data.id")).longValue();
            expectBiz(postJson("/api/appeals", student, "{\"gradeId\":" + grade1 + ",\"reason\":\"重复异议\"}"), 400, "已提交过异议");
            String endorseBody = postJson("/api/appeals/" + appeal1 + "/teacher-handle", teacher, "{\"reject\":false,\"text\":\"核查属实，建议改分\"}");
            assertThat((String) JsonPath.read(endorseBody, "$.data.status")).isEqualTo("PENDING");
            assertThat((String) JsonPath.read(endorseBody, "$.data.teacherOpinion")).isEqualTo("核查属实，建议改分");
            String acceptBody = postJson("/api/appeals/" + appeal1 + "/admin-handle", admin, "{\"accept\":true,\"reply\":\"同意改分\",\"usualScore\":85,\"experimentScore\":90,\"finalScore\":90}");
            assertThat((String) JsonPath.read(acceptBody, "$.data.status")).isEqualTo("ACCEPTED");
            assertThat(num(acceptBody, "$.data.handlerId")).isEqualTo(adminUserId);
            assertThat(jdbc.queryForObject("SELECT total_score FROM grade WHERE id=" + grade1, java.math.BigDecimal.class)).isEqualByComparingTo("89.0");
            List<Map<String, Object>> logs1 = jdbc.queryForList("SELECT field, old_value, new_value, operator_id, reason FROM grade_change_log WHERE grade_id=" + grade1 + " ORDER BY id");
            assertThat(logs1).hasSize(4); // usual_score/final_score/total_score/grade_point
            assertThat(logs1).allSatisfy(row -> {
                assertThat(((Number) row.get("operator_id")).longValue()).isEqualTo(adminUserId);
                assertThat((String) row.get("reason")).isEqualTo("同意改分");
            });
            assertThat(logs1).anySatisfy(row -> {
                assertThat(row.get("field")).isEqualTo("total_score");
                assertThat(row.get("old_value")).isEqualTo("86.8");
                assertThat(row.get("new_value")).isEqualTo("89.0");
            });

            // 教务直接改分端点：85/90/92 → 90.2，再留痕 3 条
            String changeBody = postJson("/api/grades/" + grade1 + "/change", admin, "{\"usualScore\":85,\"experimentScore\":90,\"finalScore\":92,\"reason\":\"复核加分\"}");
            assertThat(num(changeBody, "$.data.totalScore")).isEqualTo(90.2);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM grade_change_log WHERE grade_id=" + grade1, Long.class)).isEqualTo(7L);

            // 补考：及格成绩无资格；不及格成绩录 75 → 不变式 flag=1，effective 60/绩点 1.0
            expectBiz(postJson("/api/grades/" + grade1 + "/makeup", teacher, "{\"makeupScore\":75}"), 400, "总评成绩及格，不具备补考资格");
            putJson("/api/grades/" + grade2, teacher, "{\"usualScore\":40,\"experimentScore\":50,\"finalScore\":50}");
            postJson("/api/grades/" + grade2 + "/submit", teacher, "");
            postJson("/api/grades/" + grade2 + "/review", admin, "{\"approved\":true}");
            String makeupBody = postJson("/api/grades/" + grade2 + "/makeup", teacher, "{\"makeupScore\":75}");
            assertThat(num(makeupBody, "$.data.makeupScore")).isEqualTo(75.0);
            assertThat(num(makeupBody, "$.data.isMakeupPassed")).isEqualTo(1);
            Map<String, Object> mk = jdbc.queryForMap("SELECT makeup_score, is_makeup_passed FROM grade WHERE id=" + grade2);
            assertThat((java.math.BigDecimal) mk.get("makeup_score")).isEqualByComparingTo("75.0");
            assertThat(((Number) mk.get("is_makeup_passed")).intValue()).isEqualTo(1);

            // 学生视图：两条已发布；补考行 effective 60/1.00；同课重修 GPA 取最高 4.02；排名 Task10 真实实现
            myBody = mockMvc.perform(get("/api/grades/my").header("Authorization", "Bearer " + student))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            List<Map<String, Object>> rows = JsonPath.read(myBody, "$.data.grades");
            assertThat(rows).hasSize(2);
            Map<String, Object> mkRow = rows.stream().filter(r -> ((Number) r.get("id")).longValue() == grade2).findFirst().orElseThrow();
            assertThat(((Number) mkRow.get("effectiveTotal")).doubleValue()).isEqualTo(60.0);
            assertThat(((Number) mkRow.get("effectivePoint")).doubleValue()).isEqualTo(1.00);
            assertThat(num(myBody, "$.data.gpa")).isEqualTo(4.02);

            // 异议三态之 REJECTED：第二条成绩异议被教师驳回（必填答复）
            long appeal2 = ((Number) JsonPath.read(postJson("/api/appeals", student, "{\"gradeId\":" + grade2 + ",\"reason\":\"补考分数有误\"}"), "$.data.id")).longValue();
            expectBiz(postJson("/api/appeals/" + appeal2 + "/teacher-handle", teacher, "{\"reject\":true,\"text\":\"\"}"), 400, "驳回必须填写答复");
            String rejectBody = postJson("/api/appeals/" + appeal2 + "/teacher-handle", teacher, "{\"reject\":true,\"text\":\"评分无误\"}");
            assertThat((String) JsonPath.read(rejectBody, "$.data.status")).isEqualTo("REJECTED");
            assertThat((String) JsonPath.read(rejectBody, "$.data.reply")).isEqualTo("评分无误");

            // @Log 真实 AOP：覆盖选课、成绩录入/提交/审核/改分/补考与异议处理；失败或越权请求不留成功操作日志
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_operation_log WHERE id > " + logBefore, Long.class)).isEqualTo(18L);
            List<Map<String, Object>> actionCounts = jdbc.queryForList(
                    "SELECT action, COUNT(*) AS cnt FROM sys_operation_log WHERE id > " + logBefore + " GROUP BY action");
            assertThat(actionCounts)
                    .extracting(row -> row.get("action") + "=" + ((Number) row.get("cnt")).longValue())
                    .containsExactlyInAnyOrder(
                            "学生选课=2",
                            "保存成绩草稿=3",
                            "提交成绩=3",
                            "审核成绩=3",
                            "修改已发布成绩=1",
                            "录入补考成绩=1",
                            "学生提出异议=2",
                            "教师处理异议=2",
                            "教务处理异议=1");
            Map<String, Object> opLog = jdbc.queryForMap("SELECT module, action, operator_id, ip, detail FROM sys_operation_log WHERE id > " + logBefore + " AND action='审核成绩' LIMIT 1");
            assertThat(opLog.get("module")).isEqualTo("成绩管理");
            assertThat(((Number) opLog.get("operator_id")).longValue()).isEqualTo(adminUserId);
            assertThat((String) opLog.get("ip")).isNotBlank();
            assertThat((String) opLog.get("detail")).contains("review");
        } finally {
            if (origStart != null && origEnd != null) {
                jdbc.update("UPDATE semester SET selection_start=?, selection_end=? WHERE id=?", origStart, origEnd, semesterId);
            } else {
                jdbc.update("UPDATE semester SET selection_start=NULL, selection_end=NULL WHERE id=" + semesterId);
            }
            jdbc.update("DELETE FROM sys_operation_log WHERE id > " + logBefore);
            if (!tcIds.isEmpty()) {
                String ids = tcIds.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElseThrow();
                jdbc.update("DELETE ga FROM grade_appeal ga JOIN grade g ON ga.grade_id=g.id JOIN enrollment e ON g.enrollment_id=e.id WHERE e.teaching_class_id IN (" + ids + ")");
                jdbc.update("DELETE gl FROM grade_change_log gl JOIN grade g ON gl.grade_id=g.id JOIN enrollment e ON g.enrollment_id=e.id WHERE e.teaching_class_id IN (" + ids + ")");
                jdbc.update("DELETE g FROM grade g JOIN enrollment e ON g.enrollment_id=e.id WHERE e.teaching_class_id IN (" + ids + ")");
                jdbc.update("DELETE FROM enrollment WHERE teaching_class_id IN (" + ids + ")");
                jdbc.update("DELETE FROM teaching_class WHERE id IN (" + ids + ")");
            }
            if (studentId > 0) { jdbc.update("DELETE FROM student WHERE id=" + studentId); }
            jdbc.update("DELETE FROM sys_user WHERE username='" + studentNo + "'");
            if (classId > 0) { jdbc.update("DELETE FROM class_info WHERE id=" + classId); }
            if (majorId > 0) { jdbc.update("DELETE FROM major WHERE id=" + majorId); }
            if (courseId > 0) { jdbc.update("DELETE FROM course WHERE id=" + courseId); }
            if (deptId > 0) { jdbc.update("DELETE FROM department WHERE id=" + deptId); }
        }
    }
}
