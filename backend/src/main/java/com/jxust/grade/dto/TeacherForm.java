package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

/** TeacherForm 表单。 */
public record TeacherForm(
        @NotBlank(message = "工号不能为空") @Size(max = 20, message = "工号长度不能超过20") String teacherNo,
        @NotBlank(message = "姓名不能为空") @Size(max = 50, message = "姓名长度不能超过50") String name,
        @Pattern(regexp = "男|女", message = "性别只能为男或女") String gender,
        @Size(max = 20, message = "职称长度不能超过20") String title,
        @NotNull(message = "所属院系不能为空") Long departmentId
) {
}
