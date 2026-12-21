package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** DepartmentForm 表单。 */
public record DepartmentForm(
        @NotBlank(message = "院系代码不能为空") @Size(max = 20, message = "院系代码长度不能超过20") String code,
        @NotBlank(message = "院系名称不能为空") @Size(max = 50, message = "院系名称长度不能超过50") String name
) {
}
