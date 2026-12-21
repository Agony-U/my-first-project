package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** 教务改分：三项新分数（权重0项可null）+ 必填理由。 */
public record ChangeRequest(BigDecimal usualScore, BigDecimal experimentScore, BigDecimal finalScore,
                            @NotBlank(message = "改分理由不能为空")
                            @Size(max = 255, message = "改分理由不能超过255字") String reason) {
}
