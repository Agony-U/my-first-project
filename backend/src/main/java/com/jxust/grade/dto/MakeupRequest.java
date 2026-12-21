package com.jxust.grade.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** 教师录入补考成绩。 */
public record MakeupRequest(@NotNull(message = "补考成绩不能为空") BigDecimal makeupScore) {
}
