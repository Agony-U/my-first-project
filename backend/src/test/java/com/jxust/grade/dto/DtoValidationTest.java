package com.jxust.grade.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** 修复轮 Minor#2：DTO @Size 长度校验——超长串应返回明确中文400，而非落到误导性「存在关联数据，无法删除」。
 *  final-fix F2/F5/F7：管理员答复对齐 reason VARCHAR(255)；整型上界对齐列宽；新密码长度对齐前端 6-32。 */
class DtoValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static String longText(int n) {
        return "字".repeat(n);
    }

    @Test
    void appealReasonOver500Rejected() {
        Set<ConstraintViolation<AppealRequest>> violations = validator.validate(new AppealRequest(1L, longText(501)));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("异议理由不能超过500字"));
    }

    @Test
    void changeReasonOver255Rejected() {
        Set<ConstraintViolation<ChangeRequest>> violations =
                validator.validate(new ChangeRequest(null, null, null, longText(256)));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("改分理由不能超过255字"));
    }

    @Test
    void reviewRejectReasonOver255Rejected() {
        Set<ConstraintViolation<ReviewRequest>> violations = validator.validate(new ReviewRequest(false, longText(256)));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("驳回理由不能超过255字"));
    }

    @Test
    void teacherTextOver500Rejected() {
        Set<ConstraintViolation<TeacherHandleRequest>> violations =
                validator.validate(new TeacherHandleRequest(true, longText(501)));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("处理意见不能超过500字"));
    }

    // ---------- final-fix F2：管理员处理答复对齐 grade_change_log.reason VARCHAR(255) ----------

    @Test
    void adminReplyOver255Rejected() {
        Set<ConstraintViolation<AdminHandleRequest>> violations =
                validator.validate(new AdminHandleRequest(true, longText(256), null, null, null));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("处理答复不能超过255字"));
    }

    @Test
    void withinLimitPasses() {
        assertThat(validator.validate(new AppealRequest(1L, longText(500)))).isEmpty();
        assertThat(validator.validate(new ChangeRequest(null, null, null, longText(255)))).isEmpty();
        assertThat(validator.validate(new ReviewRequest(false, longText(255)))).isEmpty();
        assertThat(validator.validate(new TeacherHandleRequest(true, longText(500)))).isEmpty();
        assertThat(validator.validate(new AdminHandleRequest(true, longText(255), null, null, null))).isEmpty();
    }

    // ---------- final-fix F5：整型表单上界对齐数据库列宽（TINYINT→127，SMALLINT→32767） ----------

    @Test
    void majorDurationOver127Rejected() {
        Set<ConstraintViolation<MajorForm>> violations =
                validator.validate(new MajorForm(1L, "CS01", "计算机科学与技术", 128));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("学制不能超过127"));
    }

    @Test
    void studentEnrollmentYearOver32767Rejected() {
        Set<ConstraintViolation<StudentForm>> violations =
                validator.validate(new StudentForm("2023010101", "张伟", "男", 1L, 32768, "在读"));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("入学年份不能超过32767"));
    }

    @Test
    void classGradeOver32767Rejected() {
        Set<ConstraintViolation<ClassForm>> violations = validator.validate(new ClassForm(1L, "计科2301", 32768));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("入学年份不能超过32767"));
    }

    @Test
    void courseHoursOver32767Rejected() {
        Set<ConstraintViolation<CourseForm>> violations = validator.validate(new CourseForm(
                "C001", "高等数学", new BigDecimal("3"), 32768, "PUBLIC_REQUIRED", 1L, 20, 20, 60));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("学时不能超过32767"));
    }

    @Test
    void integerUpperBoundsPass() {
        assertThat(validator.validate(new MajorForm(1L, "CS01", "计算机科学与技术", 127))).isEmpty();
        assertThat(validator.validate(new StudentForm("2023010101", "张伟", "男", 1L, 32767, "在读"))).isEmpty();
        assertThat(validator.validate(new ClassForm(1L, "计科2301", 32767))).isEmpty();
        assertThat(validator.validate(new CourseForm("C001", "高等数学", new BigDecimal("3"), 32767, "PUBLIC_REQUIRED", 1L, 20, 20, 60))).isEmpty();
    }

    // ---------- final-fix F7：新密码长度对齐前端 MainLayout 的 6-32 ----------

    @Test
    void newPasswordTooShortRejected() {
        Set<ConstraintViolation<ChangePasswordRequest>> violations =
                validator.validate(new ChangePasswordRequest("old123456", "12345"));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("新密码长度必须在6到32位之间"));
    }

    @Test
    void newPasswordTooLongRejected() {
        Set<ConstraintViolation<ChangePasswordRequest>> violations =
                validator.validate(new ChangePasswordRequest("old123456", "a".repeat(33)));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("新密码长度必须在6到32位之间"));
    }

    @Test
    void newPasswordBoundsPass() {
        assertThat(validator.validate(new ChangePasswordRequest("old123456", "123456"))).isEmpty();
        assertThat(validator.validate(new ChangePasswordRequest("old123456", "a".repeat(32)))).isEmpty();
    }
}
