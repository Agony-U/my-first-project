package com.jxust.grade;

import com.jayway.jsonpath.JsonPath;
import com.jxust.grade.entity.SysUser;
import com.jxust.grade.mapper.SysUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 管理员重置密码全链路：仅 ADMIN 可调用，恢复初始密码 123456 并写入审计日志。 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminPasswordResetIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private SysUserMapper userMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String login(String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.data.token");
    }

    @Test
    @SuppressWarnings("unchecked")
    void adminResetsForgottenPasswordAndAudits() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000_000L);
        String username = "RST" + suffix;
        SysUser testUser = new SysUser();
        testUser.setUsername(username);
        testUser.setPassword(passwordEncoder.encode("forgotten-pass-123"));
        testUser.setRole("STUDENT");
        testUser.setRealName("重置密码测试用户");
        testUser.setStatus(1);
        testUser.setCreatedAt(LocalDateTime.now());
        userMapper.insert(testUser);
        assertNotNull(testUser.getId());
        try {
            // 重置前旧密码可登录；普通学生调用重置端点必须被拒绝（403）
            String studentToken = login(username, "forgotten-pass-123");
            mockMvc.perform(post("/api/users/" + testUser.getId() + "/reset-password")
                            .header("Authorization", "Bearer " + studentToken))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(403));
            // 未登录不可调用
            mockMvc.perform(post("/api/users/" + testUser.getId() + "/reset-password"))
                    .andExpect(status().isUnauthorized());

            String admin = login("admin", "123456");
            mockMvc.perform(post("/api/users/" + testUser.getId() + "/reset-password")
                            .header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
            // 旧密码失效，初始密码 123456 可登录
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"" + username + "\",\"password\":\"forgotten-pass-123\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("用户名或密码错误"));
            login(username, "123456");

            String logs = mockMvc.perform(get("/api/operation-logs")
                            .param("module", "用户管理").param("page", "1").param("size", "100")
                            .header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            List<Map<String, Object>> records = JsonPath.read(logs, "$.data.records");
            assertTrue(records.stream().anyMatch(r -> "重置登录密码".equals(r.get("action"))
                    && String.valueOf(r.get("detail")).contains(String.valueOf(testUser.getId()))));

            mockMvc.perform(post("/api/users/999999999/reset-password")
                            .header("Authorization", "Bearer " + admin))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("用户不存在"));
        } finally {
            // 审计日志属于真实写入：按本次参数精确清理，避免反复跑测试积累孤儿日志
            jdbcTemplate.update(
                    "DELETE FROM sys_operation_log WHERE module = ? AND action = ? AND detail LIKE ?",
                    "用户管理", "重置登录密码", "%[" + testUser.getId() + "]");
            userMapper.deleteById(testUser.getId());
        }
    }
}
