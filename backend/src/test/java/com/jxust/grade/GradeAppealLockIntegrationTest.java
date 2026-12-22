package com.jxust.grade;

import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.ScoreInput;
import com.jxust.grade.service.AppealService;
import com.jxust.grade.service.GradeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 并发写回归：另一事务已锁行并改变状态时，本事务的写请求必须等待其提交，
 * 再基于最新状态校验；修复前普通 selectById 读到旧 DRAFT/PENDING 快照，会在锁释放后覆盖新状态。
 * 用 TransactionTemplate 主动持锁制造确定性的交错，不依赖偶然的线程调度。
 */
@SpringBootTest
class GradeAppealLockIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private GradeService gradeService;
    @Autowired private AppealService appealService;
    @Autowired private PlatformTransactionManager txManager;

    private long teacherUserId;
    private long studentId;
    private long tcId;
    private long enrollmentId;
    private long gradeId;

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @BeforeEach
    void createMinimalFixture() {
        teacherUserId = jdbc.queryForObject(
                "SELECT user_id FROM teacher WHERE teacher_no = 'T002'", Long.class);
        long teacherId = jdbc.queryForObject(
                "SELECT id FROM teacher WHERE teacher_no = 'T002'", Long.class);
        studentId = jdbc.queryForObject("SELECT id FROM student ORDER BY id LIMIT 1", Long.class);
        long courseId = jdbc.queryForObject(
                "SELECT id FROM course WHERE usual_weight=20 AND experiment_weight=20 AND final_weight=60 ORDER BY id LIMIT 1",
                Long.class);
        long semesterId = jdbc.queryForObject(
                "SELECT id FROM semester WHERE is_current = 1 LIMIT 1", Long.class);

        Map<String, Object> tc = new HashMap<>();
        tc.put("course_id", courseId);
        tc.put("teacher_id", teacherId);
        tc.put("semester_id", semesterId);
        tc.put("capacity", 30);
        tc.put("day_of_week", 7);
        tc.put("start_section", 11);
        tc.put("end_section", 12);
        tc.put("weeks", "1-16周");
        tc.put("location", "并发写测试教室");
        tc.put("status", "进行中");
        tcId = insert("teaching_class", tc);

        Map<String, Object> enrollment = new HashMap<>();
        enrollment.put("student_id", studentId);
        enrollment.put("teaching_class_id", tcId);
        enrollment.put("status", "SELECTED");
        enrollment.put("is_retake", 0);
        enrollmentId = insert("enrollment", enrollment);

        gradeId = insert("grade", Map.of("enrollment_id", enrollmentId));
    }

    @AfterEach
    void removeFixture() {
        if (gradeId > 0) {
            jdbc.update("DELETE FROM grade_appeal WHERE grade_id = ?", gradeId);
            jdbc.update("DELETE FROM grade_change_log WHERE grade_id = ?", gradeId);
            jdbc.update("DELETE FROM grade WHERE id = ?", gradeId);
        }
        if (enrollmentId > 0) jdbc.update("DELETE FROM enrollment WHERE id = ?", enrollmentId);
        if (tcId > 0) jdbc.update("DELETE FROM teaching_class WHERE id = ?", tcId);
    }

    private long insert(String table, Map<String, Object> values) {
        Number id = new SimpleJdbcInsert(jdbc)
                .withTableName(table)
                .usingColumns(values.keySet().toArray(String[]::new))
                .usingGeneratedKeyColumns("id")
                .executeAndReturnKey(values);
        return id.longValue();
    }

    private long createPendingAppeal() {
        jdbc.update("UPDATE grade SET status='PUBLISHED', usual_score=80, experiment_score=80, final_score=80, "
                + "total_score=80, grade_point=3.00, published_at=NOW() WHERE id=?", gradeId);
        Map<String, Object> appeal = new HashMap<>();
        appeal.put("grade_id", gradeId);
        appeal.put("student_id", studentId);
        appeal.put("reason", "并发处理回归测试");
        appeal.put("status", "PENDING");
        return insert("grade_appeal", appeal);
    }

    private long lockWaitCount() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits", Long.class);
        return n == null ? 0L : n;
    }

    /** 主线程持锁并修改目标行，同时异步发起业务写；确认业务线程在 data_lock_waits 中等待后才释放。 */
    private String callWhileRowLocked(String lockSql, long rowId, Callable<String> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch callStarted = new CountDownLatch(1);
        try {
            Future<?> holder = pool.submit(() -> new TransactionTemplate(txManager).executeWithoutResult(status -> {
                jdbc.update(lockSql, rowId);
                locked.countDown();
                try {
                    if (!release.await(30, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("持锁事务等待释放超时");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }));
            assertThat(locked.await(30, TimeUnit.SECONDS)).as("持锁事务已开始").isTrue();
            long baseline = lockWaitCount();
            Future<String> outcome = pool.submit(() -> {
                callStarted.countDown();
                try {
                    return call.call();
                } catch (BizException e) {
                    return "BIZ:" + e.getMessage();
                } catch (Throwable t) {
                    return "ERR:" + t.getClass().getSimpleName() + ":" + t.getMessage();
                }
            });
            assertThat(callStarted.await(30, TimeUnit.SECONDS)).as("业务调用已发起").isTrue();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (System.nanoTime() < deadline && !outcome.isDone() && lockWaitCount() <= baseline) {
                Thread.sleep(20);
            }
            release.countDown();
            holder.get(30, TimeUnit.SECONDS);
            return outcome.get(30, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void saveDraftWaitsForConcurrentSubmitAndCannotOverwriteSubmittedStatus() throws Exception {
        String outcome = callWhileRowLocked("UPDATE grade SET status='SUBMITTED' WHERE id=?", gradeId,
                () -> {
                    gradeService.saveDraft(teacherUserId, gradeId, new ScoreInput(bd("90"), bd("90"), bd("90")));
                    return "OK";
                });
        assertThat(outcome).as("等待提交事务后应读到 SUBMITTED 并拒绝草稿保存").isEqualTo("BIZ:仅草稿状态可录入成绩");
        assertThat(jdbc.queryForObject("SELECT status FROM grade WHERE id=?", String.class, gradeId))
                .isEqualTo("SUBMITTED");
    }

    @Test
    void teacherRejectWaitsForConcurrentEndorsementAndCannotOverwriteIt() throws Exception {
        long appealId = createPendingAppeal();
        String outcome = callWhileRowLocked(
                "UPDATE grade_appeal SET teacher_opinion='认可并转教务复核' WHERE id=?", appealId,
                () -> {
                    appealService.teacherHandle(teacherUserId, appealId, true, "老师改口驳回");
                    return "OK";
                });
        assertThat(outcome).isEqualTo("BIZ:教师已认可并转教务，不能重复处理");
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, teacher_opinion, reply, handler_id FROM grade_appeal WHERE id=?", appealId);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("teacher_opinion")).isEqualTo("认可并转教务复核");
        assertThat(row.get("reply")).isNull();
        assertThat(row.get("handler_id")).isNull();
    }

    @Test
    void adminDuplicateAcceptanceWaitsThenRejectsWithoutWritingChangeLogs() throws Exception {
        long appealId = createPendingAppeal();
        String outcome = callWhileRowLocked(
                "UPDATE grade_appeal SET status='ACCEPTED', reply='已由另一事务处理', handled_at=NOW() WHERE id=?", appealId,
                () -> {
                    appealService.adminHandle(1L, appealId, true, "重复改分",
                            new ScoreInput(bd("90"), bd("90"), bd("90")));
                    return "OK";
                });
        assertThat(outcome).isEqualTo("BIZ:异议已处理");
        Long logs = jdbc.queryForObject("SELECT COUNT(*) FROM grade_change_log WHERE grade_id=?", Long.class, gradeId);
        assertThat(logs).as("被前事务处理的异议不得再次改分留痕").isZero();
        assertThat(jdbc.queryForObject("SELECT reply FROM grade_appeal WHERE id=?", String.class, appealId))
                .isEqualTo("已由另一事务处理");
    }
}
