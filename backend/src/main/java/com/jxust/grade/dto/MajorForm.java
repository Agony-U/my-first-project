package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

/** MajorForm 表单。 */
public record MajorForm(
        @NotNull(message = "所属院系不能为空") Long departmentId,
        @NotBlank(message = "专业代码不能为空") @Size(max = 20, message = "专业代码长度不能超过20") String code,
        @NotBlank(message = "专业名称不能为空") @Size(max = 50, message = "专业名称长度不能超过50") String name,
        // final-fix F5：上界对齐 major.duration TINYINT
        @NotNull(message = "学制不能为空") @Min(value = 1, message = "学制必须大于0") @Max(value = 127, message = "学制不能超过127") Integer duration
) {
}
