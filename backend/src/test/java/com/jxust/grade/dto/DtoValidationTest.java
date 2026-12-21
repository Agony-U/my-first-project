package com.jxust.grade.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** 修复轮 Minor#2：DTO @Size 长度校验——超长串应返回明确中文400，而非落到误导性「存在关联数据，无法删除」。 */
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

    @Test
    void adminReplyOver500Rejected() {
        Set<ConstraintViolation<AdminHandleRequest>> violations =
                validator.validate(new AdminHandleRequest(false, longText(501), null, null, null));
        assertThat(violations).anyMatch(v -> v.getMessage().equals("处理答复不能超过500字"));
    }

    @Test
    void withinLimitPasses() {
        assertThat(validator.validate(new AppealRequest(1L, longText(500)))).isEmpty();
        assertThat(validator.validate(new ChangeRequest(null, null, null, longText(255)))).isEmpty();
        assertThat(validator.validate(new ReviewRequest(false, longText(255)))).isEmpty();
        assertThat(validator.validate(new TeacherHandleRequest(true, longText(500)))).isEmpty();
        assertThat(validator.validate(new AdminHandleRequest(false, longText(500), null, null, null))).isEmpty();
    }
}
