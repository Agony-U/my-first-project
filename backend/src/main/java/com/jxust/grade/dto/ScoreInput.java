package com.jxust.grade.dto;

import java.math.BigDecimal;

/** 教师录入的三项分数。权重为 0 的项允许为 null（免填）。 */
public record ScoreInput(BigDecimal usualScore, BigDecimal experimentScore, BigDecimal finalScore) {
}
