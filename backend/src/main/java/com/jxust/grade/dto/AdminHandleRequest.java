package com.jxust.grade.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** 教务处理异议：认可（联动改分，必填新分数与答复）或直接驳回（必填答复）。 */
public record AdminHandleRequest(@NotNull(message = "处理结论不能为空") Boolean accept, String reply,
                                 BigDecimal usualScore, BigDecimal experimentScore, BigDecimal finalScore) {
}
