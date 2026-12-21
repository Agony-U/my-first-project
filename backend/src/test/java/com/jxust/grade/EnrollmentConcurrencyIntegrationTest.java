package com.jxust.grade;

import com.jayway.jsonpath.JsonPath;
import com.jxust.grade.common.BizException;
import com.jxust.grade.entity.Enrollment;
import com.jxust.grade.service.EnrollmentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 并发抢课硬化（Task12 Review Focus 1）：容量 1 的教学班，10 个不同学生并发 select，
 * 必须恰好 1 人成功、其余 9 人收到「容量已满」，最终 SELECTED 计数 = 1。
 * 修复前 selectById 普通读 + 计数预检存在竞态（超卖，本测试 RED）；
 * 修复后 @Transactional 内先 FOR UPDATE 锁 teaching_class 行，同班并发 select 串行化（GREEN）。
 * 自建唯一后缀 fixture；临时放宽当前学期选课窗口并在 finally 恢复；结束按外键顺序 JDBC 清理。
 */
@SpringBootTest
@AutoConfigureMockMvc
class EnrollmentConcurrencyIntegrationTest {

    private static final int THREADS = 10;

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EnrollmentService enrollmentService;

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
        String body = mockMvc.perform(post(path).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Number id = JsonPath.read(body, "$.data.id");
        return id.longValue();
    }

    @Test
    void capacityOneConcurrentSelectExactlyOneSucceeds() throws Exception {
        String suffix = String.valueOf(System.currentTimeMillis() % 100_000_000L);
        String admin = login("admin", "123456");
        long semesterId = jdbc.queryForObject("SELECT id FROM semester WHERE is_current = 1 LIMIT 1", Long.class);
        String origStart = jdbc.queryForObject(
                "SELECT DATE_FORMAT(selection_start,'%Y-%m-%d %H:%i:%s') FROM semester WHERE id=" + semesterId, String.class);
        String origEnd = jdbc.queryForObject(
                "SELECT DATE_FORMAT(selection_end,'%Y-%m-%d %H:%i:%s') FROM semester WHERE id=" + semesterId, String.class);
        long teacherId = jdbc.queryForObject("SELECT id FROM teacher WHERE teacher_no='T002'", Long.class);
        jdbc.update("UPDATE semester SET selection_start = NOW() - INTERVAL 1 DAY, selection_end = NOW() + INTERVAL 1 DAY WHERE id = " + semesterId);

        long deptId = -1, majorId = -1, classId = -1, courseId = -1, tcId = -1;
        List<Long> studentIds = new ArrayList<>();
        List<String> studentNos = new ArrayList<>();
        try {
            deptId = create("/api/departments", admin, "{\"code\":\"DC" + suffix + "\",\"name\":\"并发学院" + suffix + "\"}");
            majorId = create("/api/majors", admin, "{\"departmentId\":" + deptId + ",\"code\":\"MC" + suffix + "\",\"name\":\"并发专业\",\"duration\":4}");
            classId = create("/api/classes", admin, "{\"majorId\":" + majorId + ",\"name\":\"并发班" + suffix + "\",\"grade\":2023}");
            for (int i = 0; i < THREADS; i++) {
                String no = "SC" + suffix + "_" + i;
                studentNos.add(no);
                studentIds.add(create("/api/students", admin,
                        "{\"studentNo\":\"" + no + "\",\"name\":\"并发生" + i + "\",\"gender\":\"男\",\"classId\":" + classId + ",\"enrollmentYear\":2023}"));
            }
            courseId = create("/api/courses", admin, "{\"code\":\"CC" + suffix + "\",\"name\":\"并发公共课\",\"credit\":2.0,\"hours\":32,"
                    + "\"category\":\"PUBLIC_REQUIRED\",\"departmentId\":" + deptId + ",\"usualWeight\":20,\"experimentWeight\":20,\"finalWeight\":60}");
            // day7 节11-12：避开既有教学班时段，容量 1 制造抢课热点
            tcId = create("/api/teaching-classes", admin, "{\"courseId\":" + courseId + ",\"teacherId\":" + teacherId
                    + ",\"semesterId\":" + semesterId + ",\"capacity\":1,\"dayOfWeek\":7,\"startSection\":11,\"endSection\":12,"
                    + "\"weeks\":\"1-16周\",\"location\":\"并发楼101\",\"status\":\"选课中\"}");

            ExecutorService pool = Executors.newFixedThreadPool(THREADS);
            CountDownLatch ready = new CountDownLatch(THREADS);
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(THREADS);
            List<String> outcomes = Collections.synchronizedList(new ArrayList<>());
            try {
                for (int i = 0; i < THREADS; i++) {
                    final long sid = studentIds.get(i);
                    final long tc = tcId;
                    pool.submit(() -> {
                        ready.countDown();
                        try {
                            start.await();
                            Enrollment e = enrollmentService.select(sid, tc);
                            outcomes.add("OK:" + e.getId());
                        } catch (BizException ex) {
                            outcomes.add("BIZ:" + ex.getMessage());
                        } catch (Exception ex) {
                            outcomes.add("ERR:" + ex.getClass().getSimpleName() + ":" + ex.getMessage());
                        } finally {
                            done.countDown();
                        }
                    });
                }
                assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
                start.countDown();
                assertThat(done.await(120, TimeUnit.SECONDS)).isTrue();
            } finally {
                pool.shutdownNow();
            }

            long okCount = outcomes.stream().filter(o -> o.startsWith("OK:")).count();
            long fullCount = outcomes.stream().filter(o -> o.equals("BIZ:容量已满")).count();
            // 修复前此处 RED：okCount > 1（超卖）；修复后恰 1 成功、9 个「容量已满」
            assertThat(okCount).as("并发成功数（期望恰1，修复前超卖>1）outcomes=%s", outcomes).isEqualTo(1);
            assertThat(fullCount).as("容量已满拒绝数 outcomes=%s", outcomes).isEqualTo(THREADS - 1);
            Long selected = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM enrollment WHERE teaching_class_id=" + tcId + " AND status='SELECTED'", Long.class);
            assertThat(selected).as("最终 SELECTED 计数").isEqualTo(1L);
            Long grades = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM grade g JOIN enrollment e ON g.enrollment_id=e.id WHERE e.teaching_class_id=" + tcId, Long.class);
            assertThat(grades).as("成功选课自动生成 DRAFT 成绩").isEqualTo(1L);
        } finally {
            if (origStart != null && origEnd != null) {
                jdbc.update("UPDATE semester SET selection_start=?, selection_end=? WHERE id=?", origStart, origEnd, semesterId);
            } else {
                jdbc.update("UPDATE semester SET selection_start=NULL, selection_end=NULL WHERE id=" + semesterId);
            }
            if (tcId > 0) {
                jdbc.update("DELETE g FROM grade g JOIN enrollment e ON g.enrollment_id=e.id WHERE e.teaching_class_id=" + tcId);
                jdbc.update("DELETE FROM enrollment WHERE teaching_class_id=" + tcId);
                jdbc.update("DELETE FROM teaching_class WHERE id=" + tcId);
            }
            for (long sid : studentIds) {
                jdbc.update("DELETE FROM student WHERE id=" + sid);
            }
            if (!studentNos.isEmpty()) {
                String in = String.join(",", studentNos.stream().map(n -> "'" + n + "'").toList());
                jdbc.update("DELETE FROM sys_user WHERE username IN (" + in + ")");
            }
            if (classId > 0) jdbc.update("DELETE FROM class_info WHERE id=" + classId);
            if (majorId > 0) jdbc.update("DELETE FROM major WHERE id=" + majorId);
            if (courseId > 0) jdbc.update("DELETE FROM course WHERE id=" + courseId);
            if (deptId > 0) jdbc.update("DELETE FROM department WHERE id=" + deptId);
        }
    }
}
