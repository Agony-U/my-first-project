package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

/** CourseForm 表单。 */
public record CourseForm(
        @NotBlank(message = "课程代码不能为空") @Size(max = 20, message = "课程代码长度不能超过20") String code,
        @NotBlank(message = "课程名称不能为空") @Size(max = 100, message = "课程名称长度不能超过100") String name,
        @NotNull(message = "学分不能为空") @DecimalMin(value = "0", inclusive = false, message = "学分必须大于0") BigDecimal credit,
        // final-fix F5：上界对齐 course.hours SMALLINT
        @NotNull(message = "学时不能为空") @Min(value = 1, message = "学时必须大于0") @Max(value = 32767, message = "学时不能超过32767") Integer hours,
        @NotBlank(message = "课程类别不能为空") String category,
        @NotNull(message = "开课院系不能为空") Long departmentId,
        @NotNull(message = "平时成绩权重不能为空") @Min(value = 0, message = "平时成绩权重必须在0到100之间") @Max(value = 100, message = "平时成绩权重必须在0到100之间") Integer usualWeight,
        @NotNull(message = "实验成绩权重不能为空") @Min(value = 0, message = "实验成绩权重必须在0到100之间") @Max(value = 100, message = "实验成绩权重必须在0到100之间") Integer experimentWeight,
        @NotNull(message = "期末成绩权重不能为空") @Min(value = 0, message = "期末成绩权重必须在0到100之间") @Max(value = 100, message = "期末成绩权重必须在0到100之间") Integer finalWeight
) {
}
