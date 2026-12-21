package com.jxust.grade.common;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/** final-fix F3：DataIntegrityViolation 文案区分长度超限/外键关联/其余，统一返回 400。 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void dataTooLongMapsToLengthMessage() {
        DataIntegrityViolationException e = new DataIntegrityViolationException("wrap",
                new SQLException("Data too long for column 'reason' at row 1"));
        ResponseEntity<Result<Void>> resp = handler.handleDataIntegrity(e);
        assertThat(resp.getStatusCode().value()).isEqualTo(400);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().message()).isEqualTo("输入内容超出长度限制，请缩短后重试");
    }

    @Test
    void foreignKeyMapsToRelationMessage() {
        DataIntegrityViolationException e = new DataIntegrityViolationException("wrap", new SQLException(
                "Cannot delete or update a parent row: a foreign key constraint fails (`grade_db`.`enrollment`, "
                        + "CONSTRAINT `fk_enrollment_teaching_class` FOREIGN KEY (`teaching_class_id`) REFERENCES `teaching_class` (`id`))"));
        ResponseEntity<Result<Void>> resp = handler.handleDataIntegrity(e);
        assertThat(resp.getStatusCode().value()).isEqualTo(400);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().message()).isEqualTo("存在关联数据，无法删除");
    }

    @Test
    void otherIntegrityMapsToNeutralMessage() {
        DataIntegrityViolationException e = new DataIntegrityViolationException(
                "Duplicate entry 'CS01' for key 'major.uk_code'");
        ResponseEntity<Result<Void>> resp = handler.handleDataIntegrity(e);
        assertThat(resp.getStatusCode().value()).isEqualTo(400);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().message()).isEqualTo("数据校验失败，请检查输入或关联数据");
    }
}
