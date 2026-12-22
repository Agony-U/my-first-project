package com.jxust.grade;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 课程/学期读权限放开集成测试（Task9 fix round1 Important#1，MockMvc 全安全链，需 dev MySQL grade_db）：
 * 类级 ADMIN-only 改为写方法级 ADMIN-only 后——TEACHER/STUDENT GET /api/courses、/api/semesters → 200
 * （教师录入页权重/学期参考依赖，兼 Minor#8 冒烟）；未登录 → 401；TEACHER 写（POST/PUT/DELETE）→ 403「无权限访问」；
 * ADMIN 写仍 200（创建后自清，残留 0）。
 */
@SpringBootTest
@AutoConfigureMockMvc
class CourseSemesterReadAccessIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private String login(String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.data.token");
    }

    private String auth(String token) {
        return "Bearer " + token;
    }

    private String courseJson(String code) {
        return courseJson(code, 1L);
    }

    private String courseJson(String code, long departmentId) {
        return "{\"code\":\"" + code + "\",\"name\":\"读写权限测试课程\"" + ",\"credit\":2,\"hours\":32,"
                + "\"category\":\"PUBLIC_ELECTIVE\",\"departmentId\":" + departmentId + ","
                + "\"usualWeight\":30,\"experimentWeight\":0,\"finalWeight\":70}";
    }

    /** 测试不硬编码业务数据审计 id：从院系列表取真实存在的院系，避免全量 data.sql 重载后 seed id 变化导致误报。 */
    private long anyDepartmentId(String adminToken) throws Exception {
        String body = mockMvc.perform(get("/api/departments?page=1&size=10").header("Authorization", auth(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Number id = JsonPath.read(body, "$.data.records[0].id");
        assertThat(id.longValue()).isPositive();
        return id.longValue();
    }

    private String semesterJson() {
        return "{\"name\":\"读写权限测试学期\",\"startDate\":\"2027-02-01\",\"endDate\":\"2027-07-01\","
                + "\"selectionStart\":\"2027-01-01T00:00:00\",\"selectionEnd\":\"2027-01-20T23:59:59\",\"isCurrent\":0}";
    }

    @Test
    void teacherCanReadCoursesSemestersAndOwnClasses() throws Exception {
        String teacher = login("T002", "123456");
        mockMvc.perform(get("/api/courses").header("Authorization", auth(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/semesters").header("Authorization", auth(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        // Minor#8：教师录入页三个参考端点全链路冒烟
        mockMvc.perform(get("/api/teaching-classes/my").header("Authorization", auth(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void studentCanReadCoursesAndAnonymousGets401() throws Exception {
        String student = login("2023010102", "123456");
        mockMvc.perform(get("/api/courses").header("Authorization", auth(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/semesters").header("Authorization", auth(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/api/courses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(get("/api/semesters"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void teacherCannotWriteCoursesOrSemesters() throws Exception {
        String teacher = login("T002", "123456");
        // 方法级 @PreAuthorize 先于服务层拒绝：用不存在的 id，即使注解缺失也不会误改种子数据
        mockMvc.perform(post("/api/courses").header("Authorization", auth(teacher))
                        .contentType(MediaType.APPLICATION_JSON).content(courseJson("TR1DENIED")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("无权限访问"));
        mockMvc.perform(put("/api/courses/999999").header("Authorization", auth(teacher))
                        .contentType(MediaType.APPLICATION_JSON).content(courseJson("TR1DENIED")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(delete("/api/courses/999999").header("Authorization", auth(teacher)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(post("/api/semesters").header("Authorization", auth(teacher))
                        .contentType(MediaType.APPLICATION_JSON).content(semesterJson()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(put("/api/semesters/999999").header("Authorization", auth(teacher))
                        .contentType(MediaType.APPLICATION_JSON).content(semesterJson()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(delete("/api/semesters/999999").header("Authorization", auth(teacher)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void adminCanStillCreateAndDeleteCourse() throws Exception {
        String admin = login("admin", "123456");
        String code = "TR1" + (System.currentTimeMillis() % 100_000_000L);
        long id = 0;
        try {
            String body = mockMvc.perform(post("/api/courses").header("Authorization", auth(admin))
                            .contentType(MediaType.APPLICATION_JSON).content(courseJson(code, anyDepartmentId(admin))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            id = ((Number) JsonPath.read(body, "$.data.id")).longValue();
            assertThat(id).isPositive();
        } finally {
            if (id > 0) {
                mockMvc.perform(delete("/api/courses/" + id).header("Authorization", auth(admin)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value(0));
            }
        }
    }
}
