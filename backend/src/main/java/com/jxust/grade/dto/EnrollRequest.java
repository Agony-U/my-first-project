package com.jxust.grade.dto;

import jakarta.validation.constraints.NotNull;

/** 选课请求：学生 id 一律取当前登录用户，不信任前端传入。 */
public record EnrollRequest(@NotNull(message = "教学班不能为空") Long teachingClassId) {
}