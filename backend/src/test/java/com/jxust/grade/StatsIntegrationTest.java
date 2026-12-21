package com.jxust.grade;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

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
 * 统计 + 导出集成测试（Task10，MockMvc 全安全链，需 dev MySQL grade_db / 3307 override）：
 * ADMIN overview/by-department/by-class/semester-trend 200；TEACHER course 本人班 200、非本人 403；
 * STUDENT student/me 200、访问 ADMIN 端点 403；exports/grades 教师本人班 200 xlsx、非本人 403；exports/transcript STUDENT 200 xlsx。
 * 夹具自建自清，finally 按外键顺序清理 + 还原学期窗口，跑后残留 0。
 */
@SpringBootTest
@AutoConfigureMockMvc
class StatsIntegrationTest {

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

    private String getBody(String path, String token) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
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

    private void publish(String teacher, String admin, long gradeId, String u, String e, String f) throws Exception {
        putJson("/api/grades/" + gradeId, teacher, "{\"usualScore\":" + u + ",\"experimentScore\":" + e + ",\"finalScore\":" + f + "}");
        postJson("/api/grades/" + gradeId + "/submit", teacher, "");
        postJson("/api/grades/" + gradeId + "/review", admin, "{\"approved\":true}");
    }

    @Test
    void statsAndExportFullSecurityChain() throws Exception {
        String suffix = String.valueOf(System.currentTimeMillis() % 100_000_000L);
        String admin = login("admin", "123456");
        String t002 = login("T002", "123456");
        String t003 = login("T003", "123456");
        long teacherId1 = jdbc.queryForObject("SELECT id FROM teacher WHERE teacher_no='T002'", Long.class);
        long teacherId2 = jdbc.queryForObject("SELECT id FROM teacher WHERE teacher_no='T003'", Long.class);
        long semesterId = jdbc.queryForObject("SELECT id FROM semester WHERE is_current = 1 LIMIT 1", Long.class);
        String origStart = jdbc.queryForObject("SELECT DATE_FORMAT(selection_start,'%Y-%m-%d %H:%i:%s') FROM semester WHERE id=" + semesterId, String.class);
        String origEnd = jdbc.queryForObject("SELECT DATE_FORMAT(selection_end,'%Y-%m-%d %H:%i:%s') FROM semester WHERE id=" + semesterId, String.class);
        long logBefore = jdbc.queryForObject("SELECT COALESCE(MAX(id),0) FROM sys_operation_log", Long.class);

        long deptId = -1, majorId = -1, classId = -1, courseId = -1, s1Id = -1, s2Id = -1;
        List<Long> tcIds = new ArrayList<>();
        String s1No = "ST1" + suffix;
        String s2No = "ST2" + suffix;
        jdbc.update("UPDATE semester SET selection_start = NOW() - INTERVAL 1 DAY, selection_end = NOW() + INTERVAL 1 DAY WHERE id = " + semesterId);
        try {
            deptId = create("/api/departments", admin, "{\"code\":\"SD" + suffix + "\",\"name\":\"统计学院" + suffix + "\"}");
            majorId = create("/api/majors", admin, "{\"departmentId\":" + deptId + ",\"code\":\"SM" + suffix + "\",\"name\":\"统计专业\",\"duration\":4}");
            classId = create("/api/classes", admin, "{\"majorId\":" + majorId + ",\"name\":\"统计班" + suffix + "\",\"grade\":2023}");
            s1Id = create("/api/students", admin, "{\"studentNo\":\"" + s1No + "\",\"name\":\"统计甲\",\"gender\":\"男\",\"classId\":" + classId + ",\"enrollmentYear\":2023}");
            s2Id = create("/api/students", admin, "{\"studentNo\":\"" + s2No + "\",\"name\":\"统计乙\",\"gender\":\"女\",\"classId\":" + classId + ",\"enrollmentYear\":2023}");
            courseId = create("/api/courses", admin, "{\"code\":\"SC" + suffix + "\",\"name\":\"统计课程\",\"credit\":3.0,\"hours\":48,\"category\":\"PUBLIC_REQUIRED\",\"departmentId\":" + deptId + ",\"usualWeight\":20,\"experimentWeight\":20,\"finalWeight\":60}");
            long tc1 = create("/api/teaching-classes", admin, tcJson(courseId, teacherId1, semesterId, 1));
            long tc2 = create("/api/teaching-classes", admin, tcJson(courseId, teacherId2, semesterId, 2));
            tcIds.add(tc1); tcIds.add(tc2);
            String s1 = login(s1No, "123456");
            String s2 = login(s2No, "123456");

            long enr1 = ((Number) JsonPath.read(postJson("/api/enrollments", s1, "{\"teachingClassId\":" + tc1 + "}"), "$.data.id")).longValue();
            long enr2 = ((Number) JsonPath.read(postJson("/api/enrollments", s2, "{\"teachingClassId\":" + tc1 + "}"), "$.data.id")).longValue();
            long enr3 = ((Number) JsonPath.read(postJson("/api/enrollments", s1, "{\"teachingClassId\":" + tc2 + "}"), "$.data.id")).longValue();
            long g1 = jdbc.queryForObject("SELECT id FROM grade WHERE enrollment_id=" + enr1, Long.class);
            long g2 = jdbc.queryForObject("SELECT id FROM grade WHERE enrollment_id=" + enr2, Long.class);
            long g3 = jdbc.queryForObject("SELECT id FROM grade WHERE enrollment_id=" + enr3, Long.class);

            // T002 班：甲 80/80/80→80；乙 50/50/50→50 补考75→effective60
            publish(t002, admin, g1, "80", "80", "80");
            publish(t002, admin, g2, "50", "50", "50");
            postJson("/api/grades/" + g2 + "/makeup", t002, "{\"makeupScore\":75}");
            // T003 班：甲 90/90/90→90（同课重修取最高）
            publish(t003, admin, g3, "90", "90", "90");

            // ADMIN overview
            String ov = getBody("/api/stats/overview", admin);
            assertThat(num(ov, "$.data.studentCount")).isGreaterThanOrEqualTo(2);
            assertThat(num(ov, "$.data.courseCount")).isGreaterThanOrEqualTo(1);
            assertThat(num(ov, "$.data.pendingAppealCount")).isGreaterThanOrEqualTo(0);

            // ADMIN by-department：含本院系，gradeCount>=3
            String dept = getBody("/api/stats/by-department", admin);
            List<Map<String, Object>> depts = JsonPath.read(dept, "$.data");
            final long deptIdFinal = deptId;
            Map<String, Object> ownDept = depts.stream().filter(d -> ((Number) d.get("departmentId")).longValue() == deptIdFinal).findFirst().orElseThrow();
            assertThat(((Number) ownDept.get("gradeCount")).longValue()).isGreaterThanOrEqualTo(3);
            assertThat(((Number) ownDept.get("studentCount")).longValue()).isEqualTo(2);

            // ADMIN by-class：甲 GPA4.00 第1、乙 GPA1.00 第2；分布5桶
            String cls = getBody("/api/stats/by-class?classId=" + classId, admin);
            assertThat(num(cls, "$.data.studentCount")).isEqualTo(2);
            List<Map<String, Object>> ranking = JsonPath.read(cls, "$.data.ranking");
            assertThat(ranking).hasSize(2);
            assertThat((String) ranking.get(0).get("studentNo")).isEqualTo(s1No);
            assertThat(((Number) ranking.get(0).get("rank")).intValue()).isEqualTo(1);
            assertThat(((Number) ranking.get(0).get("gpa")).doubleValue()).isEqualTo(4.0);
            assertThat(((Number) ranking.get(1).get("gpa")).doubleValue()).isEqualTo(1.0);
            assertThat((List<?>) JsonPath.read(cls, "$.data.distribution")).hasSize(5);

            // ADMIN semester-trend
            String trend = getBody("/api/stats/semester-trend", admin);
            assertThat((List<?>) JsonPath.read(trend, "$.data")).isNotEmpty();

            // TEACHER course 本人班 tc1：gradedCount2 avg70 pass100 excellent0
            String course = getBody("/api/stats/course?teachingClassId=" + tc1, t002);
            assertThat(num(course, "$.data.gradedCount")).isEqualTo(2);
            assertThat(num(course, "$.data.avgScore")).isEqualTo(70.0);
            assertThat(num(course, "$.data.passRate")).isEqualTo(100.0);
            assertThat(num(course, "$.data.excellentRate")).isEqualTo(0.0);
            // TEACHER 非本人班 tc2 → 403
            mockMvc.perform(get("/api/stats/course?teachingClassId=" + tc2).header("Authorization", "Bearer " + t002))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(403));

            // STUDENT student/me：甲 GPA4.00 已获学分3 classRank1 majorRank1
            String me = getBody("/api/stats/student/me", s1);
            assertThat(num(me, "$.data.gpa")).isEqualTo(4.0);
            assertThat(num(me, "$.data.earnedCredits")).isEqualTo(3.0);
            assertThat(num(me, "$.data.classRank")).isEqualTo(1);
            assertThat(num(me, "$.data.majorRank")).isEqualTo(1);
            assertThat((List<?>) JsonPath.read(me, "$.data.semesterTrend")).isNotEmpty();
            // STUDENT 访问 ADMIN 端点 → 403
            mockMvc.perform(get("/api/stats/overview").header("Authorization", "Bearer " + s1))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(403));
            mockMvc.perform(get("/api/stats/by-department").header("Authorization", "Bearer " + s1))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/stats/by-class?classId=" + classId).header("Authorization", "Bearer " + s1))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(403));
            mockMvc.perform(get("/api/stats/semester-trend").header("Authorization", "Bearer " + s1))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(403));

            // exports/grades 教师本人班 tc1 → 200 xlsx
            MvcResult exp = mockMvc.perform(get("/api/exports/grades?teachingClassId=" + tc1).header("Authorization", "Bearer " + t002))
                    .andExpect(status().isOk())
                    .andReturn();
            assertThat(exp.getResponse().getContentType()).isEqualTo("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            String disp = exp.getResponse().getHeader("Content-Disposition");
            assertThat(disp).contains("attachment").contains("filename*=UTF-8''");
            byte[] xlsx = exp.getResponse().getContentAsByteArray();
            assertThat(xlsx.length).isGreaterThan(0);
            assertThat(xlsx[0]).isEqualTo((byte) 'P');
            assertThat(xlsx[1]).isEqualTo((byte) 'K');
            // exports/grades 非本人班 tc2 → 403
            mockMvc.perform(get("/api/exports/grades?teachingClassId=" + tc2).header("Authorization", "Bearer " + t002))
                    .andExpect(status().isForbidden());

            // exports/transcript STUDENT 本人 → 200 xlsx
            MvcResult tr = mockMvc.perform(get("/api/exports/transcript").header("Authorization", "Bearer " + s1))
                    .andExpect(status().isOk())
                    .andReturn();
            assertThat(tr.getResponse().getContentType()).isEqualTo("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            byte[] trBytes = tr.getResponse().getContentAsByteArray();
            assertThat(trBytes.length).isGreaterThan(0);
            assertThat(trBytes[0]).isEqualTo((byte) 'P');
            assertThat(trBytes[1]).isEqualTo((byte) 'K');
            // ADMIN 访问 transcript（STUDENT-only）→ 403
            mockMvc.perform(get("/api/exports/transcript").header("Authorization", "Bearer " + admin))
                    .andExpect(status().isForbidden());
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
            if (s1Id > 0) { jdbc.update("DELETE FROM student WHERE id=" + s1Id); }
            if (s2Id > 0) { jdbc.update("DELETE FROM student WHERE id=" + s2Id); }
            jdbc.update("DELETE FROM sys_user WHERE username='" + s1No + "'");
            jdbc.update("DELETE FROM sys_user WHERE username='" + s2No + "'");
            if (classId > 0) { jdbc.update("DELETE FROM class_info WHERE id=" + classId); }
            if (majorId > 0) { jdbc.update("DELETE FROM major WHERE id=" + majorId); }
            if (courseId > 0) { jdbc.update("DELETE FROM course WHERE id=" + courseId); }
            if (deptId > 0) { jdbc.update("DELETE FROM department WHERE id=" + deptId); }
        }
    }
}