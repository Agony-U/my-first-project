package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Max;

/** ClassForm 表单。 */
public record ClassForm(
        @NotNull(message = "所属专业不能为空") Long majorId,
        @NotBlank(message = "班级名称不能为空") @Size(max = 50, message = "班级名称长度不能超过50") String name,
        // final-fix F5：上界对齐 class_info.grade SMALLINT
        @NotNull(message = "入学年份不能为空") @Max(value = 32767, message = "入学年份不能超过32767") Integer grade
) {
}
