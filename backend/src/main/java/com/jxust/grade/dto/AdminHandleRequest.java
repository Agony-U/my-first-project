package com.jxust.grade.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** 教务处理异议：认可（联动改分，必填新分数与答复）或直接驳回（必填答复）。 */
public record AdminHandleRequest(@NotNull(message = "处理结论不能为空") Boolean accept,
                                 // final-fix F2：答复会写入 grade_change_log.reason VARCHAR(255)，上限与其对齐
                                 @Size(max = 255, message = "处理答复不能超过255字") String reply,
                                 BigDecimal usualScore, BigDecimal experimentScore, BigDecimal finalScore) {
}
