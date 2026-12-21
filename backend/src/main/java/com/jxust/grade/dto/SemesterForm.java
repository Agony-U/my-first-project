package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** SemesterForm 表单。 */
public record SemesterForm(
        @NotBlank(message = "学期名称不能为空") @Size(max = 20, message = "学期名称长度不能超过20") String name,
        @NotNull(message = "开学日期不能为空") LocalDate startDate,
        @NotNull(message = "结束日期不能为空") LocalDate endDate,
        LocalDateTime selectionStart,
        LocalDateTime selectionEnd,
        @Min(value = 0, message = "是否当前学期只能为0或1") @Max(value = 1, message = "是否当前学期只能为0或1") Integer isCurrent
) {
}
