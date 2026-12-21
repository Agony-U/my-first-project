package com.jxust.grade.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 教学班创建/修改表单。服务层另做同文案校验以便纯单元测试。 */
public record TeachingClassForm(
        @NotNull(message = "课程不能为空") Long courseId,
        @NotNull(message = "教师不能为空") Long teacherId,
        @NotNull(message = "学期不能为空") Long semesterId,
        @NotNull(message = "容量必须大于0") @Min(value = 1, message = "容量必须大于0") Integer capacity,
        @NotNull(message = "星期几必须在1到7之间") @Min(value = 1, message = "星期几必须在1到7之间")
        @Max(value = 7, message = "星期几必须在1到7之间") Integer dayOfWeek,
        @NotNull(message = "节次必须在1到12之间") @Min(value = 1, message = "节次必须在1到12之间")
        @Max(value = 12, message = "节次必须在1到12之间") Integer startSection,
        @NotNull(message = "节次必须在1到12之间") @Min(value = 1, message = "节次必须在1到12之间")
        @Max(value = 12, message = "节次必须在1到12之间") Integer endSection,
        @NotBlank(message = "上课周次不能为空") @Size(max = 20, message = "上课周次长度不能超过20") String weeks,
        @Size(max = 100, message = "上课地点长度不能超过100") String location,
        String status) {
}