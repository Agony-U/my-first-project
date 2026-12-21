package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Max;

/** StudentForm 表单。 */
public record StudentForm(
        @NotBlank(message = "学号不能为空") @Size(max = 20, message = "学号长度不能超过20") String studentNo,
        @NotBlank(message = "姓名不能为空") @Size(max = 50, message = "姓名长度不能超过50") String name,
        @Pattern(regexp = "男|女", message = "性别只能为男或女") String gender,
        @NotNull(message = "所属班级不能为空") Long classId,
        // final-fix F5：上界对齐 student.enrollment_year SMALLINT
        @NotNull(message = "入学年份不能为空") @Max(value = 32767, message = "入学年份不能超过32767") Integer enrollmentYear,
        @Pattern(regexp = "在读|休学|毕业", message = "学籍状态只能为在读、休学或毕业") String status
) {
}
