package com.jxust.grade;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 基础数据 CRUD 全链路冒烟（等价 curl 冒烟，需 MySQL grade_db）：
 * admin 登录→学院→专业→班级→学生→课程→学期；学生默认密码可登录；学号改名同步登录名；删除引用校验；级联删账号。
 * 每次运行用时间戳后缀生成唯一编码，结束清理全部数据。
 */
@SpringBootTest
@AutoConfigureMockMvc
class CrudIntegrationTest {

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

    @Test
    void adminCrudChainAndStudentAccountLifecycle() throws Exception {
        String suffix = String.valueOf(System.currentTimeMillis() % 100_000_000L);
        String admin = login("admin", "123456");

        long deptId = create("/api/departments", admin,
                "{\"code\":\"D" + suffix + "\",\"name\":\"测试学院" + suffix + "\"}");
        long majorId = create("/api/majors", admin,
                "{\"departmentId\":" + deptId + ",\"code\":\"M" + suffix + "\",\"name\":\"测试专业\",\"duration\":4}");
        long classId = create("/api/classes", admin,
                "{\"majorId\":" + majorId + ",\"name\":\"测试班" + suffix + "\",\"grade\":2023}");
        String studentNo = "S" + suffix;
        long studentId = create("/api/students", admin,
                "{\"studentNo\":\"" + studentNo + "\",\"name\":\"测试学生\",\"gender\":\"男\",\"classId\":" + classId + ",\"enrollmentYear\":2023}");
        long courseId = create("/api/courses", admin,
                "{\"code\":\"C" + suffix + "\",\"name\":\"测试课程\",\"credit\":2.0,\"hours\":32,\"category\":\"PUBLIC_REQUIRED\",\"departmentId\":" + deptId + ",\"usualWeight\":20,\"experimentWeight\":20,\"finalWeight\":60}");
        long semesterId = create("/api/semesters", admin,
                "{\"name\":\"SEM" + suffix + "\",\"startDate\":\"2025-09-01\",\"endDate\":\"2026-01-15\",\"isCurrent\":0}");

        // 学生默认密码 123456 可登录
        String studentToken = login(studentNo, "123456");
        // 学生访问 ADMIN 资源 → 403
        mockMvc.perform(get("/api/students").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        // 分页 + keyword 查询
        mockMvc.perform(get("/api/students?page=1&size=10&keyword=" + studentNo)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].studentNo").value(studentNo));
        // 唯一码冲突 → 400 中文
        mockMvc.perform(post("/api/departments")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"D" + suffix + "\",\"name\":\"重复学院\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("编码已存在"));
        // 删除被引用学院 → 400 中文
        mockMvc.perform(delete("/api/departments/" + deptId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("存在关联数据，无法删除"));
        // 更新学号 → sys_user.username 同步，新学号可登录
        String newNo = "T" + suffix;
        mockMvc.perform(put("/api/students/" + studentId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNo\":\"" + newNo + "\",\"name\":\"测试学生\",\"gender\":\"男\",\"classId\":" + classId + ",\"enrollmentYear\":2023,\"status\":\"在读\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        login(newNo, "123456");
        // 删除学生（无业务记录）→ 级联删 sys_user，账号失效
        mockMvc.perform(delete("/api/students/" + studentId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + newNo + "\",\"password\":\"123456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("用户名或密码错误"));
        // 清理其余资源
        // 先删引用方（课程引用学院），最后删学院
        for (String path : new String[]{"/api/classes/" + classId, "/api/majors/" + majorId,
                "/api/courses/" + courseId, "/api/semesters/" + semesterId, "/api/departments/" + deptId}) {
            mockMvc.perform(delete(path).header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        }
    }

    @Test
    void courseWithBadWeightSumReturns400Chinese() throws Exception {
        String admin = login("admin", "123456");
        mockMvc.perform(post("/api/courses")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BADW\",\"name\":\"权重错误课程\",\"credit\":2.0,\"hours\":32,"
                                + "\"category\":\"PUBLIC_REQUIRED\",\"departmentId\":1,\"usualWeight\":20,\"experimentWeight\":20,\"finalWeight\":50}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("成绩权重之和必须为100"));
    }
}
