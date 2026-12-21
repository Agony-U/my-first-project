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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 选课/退选全链路冒烟（等价 curl，需 dev MySQL grade_db）：
 * 自建唯一后缀 fixtures；临时放宽当前学期选课窗口并在 finally 恢复；
 * 覆盖 选课成功/重复/满员/时间冲突/归属拒绝/重修标记(含补考通过)/退选/越权403/成绩态拒绝/退选后复活/窗口外/角色守卫/管理分页。
 * 结束按外键顺序 JDBC 清理全部数据。
 */
@SpringBootTest
@AutoConfigureMockMvc
class EnrollmentIntegrationTest {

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

    private void expectBiz(String body, int httpCode, String message) {
        assertThat(((Number) JsonPath.read(body, "$.code")).intValue()).isEqualTo(httpCode);
        assertThat((String) JsonPath.read(body, "$.message")).isEqualTo(message);
    }

    private String tcJson(long courseId, long teacherId, long semesterId, int capacity,
                          int day, int start, int end) {
        return "{\"courseId\":" + courseId + ",\"teacherId\":" + teacherId
                + ",\"semesterId\":" + semesterId + ",\"capacity\":" + capacity
                + ",\"dayOfWeek\":" + day + ",\"startSection\":" + start + ",\"endSection\":" + end
                + ",\"weeks\":\"1-16周\",\"location\":\"A101\",\"status\":\"选课中\"}";
    }

    @Test
    void enrollmentFullChain() throws Exception {
        String suffix = String.valueOf(System.currentTimeMillis() % 100_000_000L);
        String admin = login("admin", "123456");
        long semesterId = jdbc.queryForObject("SELECT id FROM semester WHERE is_current = 1 LIMIT 1", Long.class);
        String origStart = jdbc.queryForObject("SELECT DATE_FORMAT(selection_start,'%Y-%m-%d %H:%i:%s') FROM semester WHERE id=" + semesterId, String.class);
        String origEnd = jdbc.queryForObject("SELECT DATE_FORMAT(selection_end,'%Y-%m-%d %H:%i:%s') FROM semester WHERE id=" + semesterId, String.class);
        long teacher1 = jdbc.queryForObject("SELECT id FROM teacher WHERE teacher_no='T002'", Long.class);
        long teacher2 = jdbc.queryForObject("SELECT id FROM teacher WHERE teacher_no='T003'", Long.class);

        long dept1 = -1, dept2 = -1, majorId = -1, classId = -1, studentA = -1, studentB = -1;
        long coursePub = -1, courseMajor = -1, courseOther = -1;
        List<Long> classIds = new java.util.ArrayList<>();
        String studentNoA = "SA" + suffix;
        String studentNoB = "SB" + suffix;
        // 临时放宽当前学期选课窗口（dev 库窗口可能已过期）
        jdbc.update("UPDATE semester SET selection_start = NOW() - INTERVAL 1 DAY, selection_end = NOW() + INTERVAL 1 DAY WHERE id = " + semesterId);
        try {
            dept1 = create("/api/departments", admin, "{\"code\":\"DA" + suffix + "\",\"name\":\"选课学院A" + suffix + "\"}");
            dept2 = create("/api/departments", admin, "{\"code\":\"DB" + suffix + "\",\"name\":\"选课学院B" + suffix + "\"}");
            majorId = create("/api/majors", admin, "{\"departmentId\":" + dept1 + ",\"code\":\"MA" + suffix + "\",\"name\":\"选课专业\",\"duration\":4}");
            classId = create("/api/classes", admin, "{\"majorId\":" + majorId + ",\"name\":\"选课班" + suffix + "\",\"grade\":2023}");
            studentA = create("/api/students", admin, "{\"studentNo\":\"" + studentNoA + "\",\"name\":\"学生A\",\"gender\":\"男\",\"classId\":" + classId + ",\"enrollmentYear\":2023}");
            studentB = create("/api/students", admin, "{\"studentNo\":\"" + studentNoB + "\",\"name\":\"学生B\",\"gender\":\"女\",\"classId\":" + classId + ",\"enrollmentYear\":2023}");
            coursePub = create("/api/courses", admin, "{\"code\":\"CP" + suffix + "\",\"name\":\"公共课\",\"credit\":2.0,\"hours\":32,\"category\":\"PUBLIC_REQUIRED\",\"departmentId\":" + dept1 + ",\"usualWeight\":20,\"experimentWeight\":20,\"finalWeight\":60}");
            courseMajor = create("/api/courses", admin, "{\"code\":\"CM" + suffix + "\",\"name\":\"专业课\",\"credit\":3.0,\"hours\":48,\"category\":\"MAJOR_REQUIRED\",\"departmentId\":" + dept1 + ",\"usualWeight\":20,\"experimentWeight\":20,\"finalWeight\":60}");
            courseOther = create("/api/courses", admin, "{\"code\":\"CO" + suffix + "\",\"name\":\"外院专业课\",\"credit\":3.0,\"hours\":48,\"category\":\"MAJOR_REQUIRED\",\"departmentId\":" + dept2 + ",\"usualWeight\":20,\"experimentWeight\":20,\"finalWeight\":60}");

            // 创建校验：容量/星期/节次边界（中文文案）
            expectBiz(postJson("/api/teaching-classes", admin, tcJson(coursePub, teacher1, semesterId, 0, 1, 1, 2)), 400, "容量必须大于0");
            expectBiz(postJson("/api/teaching-classes", admin, tcJson(coursePub, teacher1, semesterId, 5, 8, 1, 2)), 400, "星期几必须在1到7之间");
            expectBiz(postJson("/api/teaching-classes", admin, tcJson(coursePub, teacher1, semesterId, 5, 1, 5, 2)), 400, "开始节次不能晚于结束节次");

            long tcPub = create("/api/teaching-classes", admin, tcJson(coursePub, teacher1, semesterId, 1, 1, 1, 2));
            classIds.add(tcPub);
            // 同学期同教师时间冲突（与 tcPub 端点相等）→ 拒绝
            expectBiz(postJson("/api/teaching-classes", admin, tcJson(coursePub, teacher1, semesterId, 5, 1, 2, 3)), 400, "教师上课时间冲突");
            long tcAdjacent = create("/api/teaching-classes", admin, tcJson(coursePub, teacher1, semesterId, 30, 1, 3, 4));
            classIds.add(tcAdjacent);
            long tcConflict = create("/api/teaching-classes", admin, tcJson(coursePub, teacher2, semesterId, 30, 1, 2, 3));
            classIds.add(tcConflict);
            long tcMajor = create("/api/teaching-classes", admin, tcJson(courseMajor, teacher1, semesterId, 30, 2, 1, 2));
            classIds.add(tcMajor);
            long tcOther = create("/api/teaching-classes", admin, tcJson(courseOther, teacher1, semesterId, 30, 3, 1, 2));
            classIds.add(tcOther);
            long tcMajor2 = create("/api/teaching-classes", admin, tcJson(courseMajor, teacher1, semesterId, 30, 4, 1, 2));
            classIds.add(tcMajor2);
            long tcMajor3 = create("/api/teaching-classes", admin, tcJson(courseMajor, teacher1, semesterId, 30, 5, 1, 2));
            classIds.add(tcMajor3);
            long tcTeacher2 = create("/api/teaching-classes", admin, tcJson(coursePub, teacher2, semesterId, 30, 6, 1, 2));
            classIds.add(tcTeacher2);

            String stuA = login(studentNoA, "123456");
            String stuB = login(studentNoB, "123456");

            // 角色守卫：学生访问 ADMIN 端点 → 403
            mockMvc.perform(get("/api/teaching-classes").header("Authorization", "Bearer " + stuA))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/enrollments").header("Authorization", "Bearer " + stuA))
                    .andExpect(status().isForbidden());

            // 选课成功
            String okBody = postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcPub + "}");
            assertThat(((Number) JsonPath.read(okBody, "$.code")).intValue()).isZero();
            assertThat((String) JsonPath.read(okBody, "$.data.status")).isEqualTo("SELECTED");
            assertThat(((Number) JsonPath.read(okBody, "$.data.isRetake")).intValue()).isZero();
            long enrollPub = ((Number) JsonPath.read(okBody, "$.data.id")).longValue();
            // Task8：选课成功自动创建 DRAFT 成绩（各分数为空）
            assertThat(jdbc.queryForObject("SELECT status FROM grade WHERE enrollment_id=" + enrollPub, String.class)).isEqualTo("DRAFT");
            // 满员（capacity=1，规则②先于④：本人重复选满员班也报容量已满）
            expectBiz(postJson("/api/enrollments", stuB, "{\"teachingClassId\":" + tcPub + "}"), 400, "容量已满");
            // 时间冲突（day1 2-3 与已选 1-2 端点相等）
            expectBiz(postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcConflict + "}"), 400, "上课时间冲突");
            // 归属不符（外院专业课）
            expectBiz(postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcOther + "}"), 400, "该课程仅限开课学院学生选修");
            // 相邻节次不冲突 + 本院专业课可选
            assertThat(((Number) JsonPath.read(postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcAdjacent + "}"), "$.code")).intValue()).isZero();
            // 重复选课（有余量的班，规则④）
            expectBiz(postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcAdjacent + "}"), 400, "已选过该教学班");
            String majorBody = postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcMajor + "}");
            assertThat(((Number) JsonPath.read(majorBody, "$.code")).intValue()).isZero();
            long enrollMajor = ((Number) JsonPath.read(majorBody, "$.data.id")).longValue();

            // 可选列表标记
            String availBody = mockMvc.perform(get("/api/teaching-classes/available").header("Authorization", "Bearer " + stuA))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            List<Map<String, Object>> avail = JsonPath.read(availBody, "$.data");
            Map<String, Object> pubRow = avail.stream().filter(r -> ((Number) r.get("id")).longValue() == tcPub).findFirst().orElseThrow();
            assertThat(pubRow.get("enrolled")).isEqualTo(true);
            assertThat(pubRow.get("eligible")).isEqualTo(true);
            assertThat(((Number) pubRow.get("selectedCount")).longValue()).isEqualTo(1L);
            Map<String, Object> conflictRow = avail.stream().filter(r -> ((Number) r.get("id")).longValue() == tcConflict).findFirst().orElseThrow();
            assertThat(conflictRow.get("conflict")).isEqualTo(true);
            Map<String, Object> otherRow = avail.stream().filter(r -> ((Number) r.get("id")).longValue() == tcOther).findFirst().orElseThrow();
            assertThat(otherRow.get("eligible")).isEqualTo(false);

            // 我的选课 + 课表
            mockMvc.perform(get("/api/enrollments/my").header("Authorization", "Bearer " + stuA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(3));
            mockMvc.perform(get("/api/enrollments/schedule").header("Authorization", "Bearer " + stuA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items.length()").value(3))
                    .andExpect(jsonPath("$.data.semesterName").isNotEmpty());

            // 越权退选 → 403；本人退选（无成绩）→ 成功
            mockMvc.perform(delete("/api/enrollments/" + enrollPub).header("Authorization", "Bearer " + stuB))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(403));
            mockMvc.perform(delete("/api/enrollments/" + enrollPub).header("Authorization", "Bearer " + stuA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
            // Task8：退选删除 DRAFT 成绩
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM grade WHERE enrollment_id=" + enrollPub, Long.class)).isZero();
            // 退选后重选：复用原记录（UNIQUE 占位复活）
            String reviveBody = postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcPub + "}");
            assertThat(((Number) JsonPath.read(reviveBody, "$.code")).intValue()).isZero();
            assertThat(((Number) JsonPath.read(reviveBody, "$.data.id")).longValue()).isEqualTo(enrollPub);
            assertThat((String) JsonPath.read(reviveBody, "$.data.status")).isEqualTo("SELECTED");
            // Task8：复活补建 DRAFT 成绩
            assertThat(jdbc.queryForObject("SELECT status FROM grade WHERE enrollment_id=" + enrollPub, String.class)).isEqualTo("DRAFT");

            // 成绩态：SUBMITTED 拒绝退选；DRAFT 允许
            jdbc.update("UPDATE grade SET status='SUBMITTED' WHERE enrollment_id=" + enrollPub);
            expectBiz2(mockMvc.perform(delete("/api/enrollments/" + enrollPub).header("Authorization", "Bearer " + stuA))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), "成绩已提交，不可退选");
            jdbc.update("UPDATE grade SET status='DRAFT' WHERE enrollment_id=" + enrollPub);
            mockMvc.perform(delete("/api/enrollments/" + enrollPub).header("Authorization", "Bearer " + stuA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));

            // 重修标记：同 course 已发布不及格 → is_retake=1；补考通过 → 0
            jdbc.update("UPDATE grade SET total_score=50.0, status='PUBLISHED' WHERE enrollment_id=" + enrollMajor);
            String retakeBody = postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcMajor2 + "}");
            assertThat(((Number) JsonPath.read(retakeBody, "$.code")).intValue()).isZero();
            assertThat(((Number) JsonPath.read(retakeBody, "$.data.isRetake")).intValue()).isEqualTo(1);
            jdbc.update("UPDATE grade SET makeup_score=70.0, is_makeup_passed=1 WHERE enrollment_id=" + enrollMajor);
            String noRetakeBody = postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcMajor3 + "}");
            assertThat(((Number) JsonPath.read(noRetakeBody, "$.code")).intValue()).isZero();
            assertThat(((Number) JsonPath.read(noRetakeBody, "$.data.isRetake")).intValue()).isZero();

            // 管理分页：ADMIN 按学生过滤；教师限本人班，他人班 403
            mockMvc.perform(get("/api/enrollments?studentId=" + studentA + "&page=1&size=10").header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(5));
            String t1 = login("T002", "123456");
            mockMvc.perform(get("/api/enrollments?teachingClassId=" + tcMajor).header("Authorization", "Bearer " + t1))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
            mockMvc.perform(get("/api/enrollments?teachingClassId=" + tcTeacher2).header("Authorization", "Bearer " + t1))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("无权查看他人教学班"));

            // 窗口外：选课与退选均拒绝
            jdbc.update("UPDATE semester SET selection_end = NOW() - INTERVAL 1 DAY WHERE id = " + semesterId);
            expectBiz(postJson("/api/enrollments", stuA, "{\"teachingClassId\":" + tcPub + "}"), 400, "不在选课时间窗口内");
            long enrollAdjacent = jdbc.queryForObject("SELECT id FROM enrollment WHERE student_id=" + studentA + " AND teaching_class_id=" + tcAdjacent, Long.class);
            expectBiz2(mockMvc.perform(delete("/api/enrollments/" + enrollAdjacent).header("Authorization", "Bearer " + stuA))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), "不在选课时间窗口内");
        } finally {
            // 恢复学期窗口
            if (origStart != null && origEnd != null) {
                jdbc.update("UPDATE semester SET selection_start=?, selection_end=? WHERE id=?", origStart, origEnd, semesterId);
            } else {
                jdbc.update("UPDATE semester SET selection_start=NULL, selection_end=NULL WHERE id=" + semesterId);
            }
            // 按外键顺序清理
            if (!classIds.isEmpty()) {
                String ids = classIds.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElseThrow();
                jdbc.update("DELETE g FROM grade g JOIN enrollment e ON g.enrollment_id=e.id WHERE e.teaching_class_id IN (" + ids + ")");
                jdbc.update("DELETE FROM enrollment WHERE teaching_class_id IN (" + ids + ")");
                jdbc.update("DELETE FROM teaching_class WHERE id IN (" + ids + ")");
            }
            if (studentA > 0) { jdbc.update("DELETE FROM student WHERE id=" + studentA); }
            if (studentB > 0) { jdbc.update("DELETE FROM student WHERE id=" + studentB); }
            jdbc.update("DELETE FROM sys_user WHERE username IN ('" + studentNoA + "','" + studentNoB + "')");
            if (classId > 0) { jdbc.update("DELETE FROM class_info WHERE id=" + classId); }
            if (majorId > 0) { jdbc.update("DELETE FROM major WHERE id=" + majorId); }
            for (long cid : new long[]{coursePub, courseMajor, courseOther}) {
                if (cid > 0) { jdbc.update("DELETE FROM course WHERE id=" + cid); }
            }
            for (long did : new long[]{dept1, dept2}) {
                if (did > 0) { jdbc.update("DELETE FROM department WHERE id=" + did); }
            }
        }
    }

    /** DELETE 等无 body 请求的业务错误断言（HTTP 400 + 中文文案）。 */
    private void expectBiz2(String body, String message) {
        assertThat(((Number) JsonPath.read(body, "$.code")).intValue()).isEqualTo(400);
        assertThat((String) JsonPath.read(body, "$.message")).isEqualTo(message);
    }
}
