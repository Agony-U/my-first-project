package com.jxust.grade.service;

import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.ScoreInput;
import com.jxust.grade.entity.Course;
import com.jxust.grade.entity.Grade;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 成绩合成/绩点/GPA 纯静态计算，规则见设计文档 §6。 */
public final class GradeCalc {

    private static final BigDecimal SIXTY = new BigDecimal("60");
    private static final BigDecimal FIFTY = new BigDecimal("50");
    private static final BigDecimal TEN = new BigDecimal("10");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal MAX_POINT = new BigDecimal("5.00");

    private GradeCalc() {
    }

    /** GPA 计算项：同一 course 多条（重修）取 effectiveTotal 最高的一条。 */
    public record GpaItem(Long courseId, BigDecimal effectiveTotal, BigDecimal credit) {
    }

    /** 加权总分 = Σ(分数×权重)/100，HALF_UP 保留 1 位；权重>0 的项缺分数时返回 null（草稿未录全）。 */
    public static BigDecimal totalOf(ScoreInput input, Course course) {
        BigDecimal[] scores = {input.usualScore(), input.experimentScore(), input.finalScore()};
        int[] weights = {course.getUsualWeight(), course.getExperimentWeight(), course.getFinalWeight()};
        BigDecimal weightedSum = BigDecimal.ZERO;
        for (int i = 0; i < scores.length; i++) {
            BigDecimal score = scores[i];
            if (score != null) {
                if (score.compareTo(BigDecimal.ZERO) < 0 || score.compareTo(HUNDRED) > 0) {
                    throw new BizException("成绩必须在0到100之间");
                }
            }
            if (weights[i] <= 0) {
                continue; // 权重 0 的项免填，也不计入总分
            }
            if (score == null) {
                return null; // 必录项缺失 → 草稿未录全
            }
            weightedSum = weightedSum.add(score.multiply(BigDecimal.valueOf(weights[i])));
        }
        return weightedSum.divide(HUNDRED, 1, RoundingMode.HALF_UP);
    }

    /**
     * 有效总评：及格的原总分优先（修复轮 Minor#4：补考通过后教务改分把 total 抬到>=60，取更正后高分）；
     * 否则补考通过（makeup_score>=60）按 60 记；否则取原总分。判据与 countFailedPublished SQL 一致。
     */
    public static BigDecimal effectiveTotal(Grade grade) {
        BigDecimal total = grade.getTotalScore();
        if (total != null && total.compareTo(SIXTY) >= 0) {
            return total;
        }
        BigDecimal makeup = grade.getMakeupScore();
        if (makeup != null && makeup.compareTo(SIXTY) >= 0) {
            return new BigDecimal("60.0");
        }
        return total;
    }

    /** 绩点：不及格 0；否则 min((分数-50)/10, 5.0)，HALF_UP 保留 2 位；null 入参返回 null。 */
    public static BigDecimal pointOf(BigDecimal effectiveTotal) {
        if (effectiveTotal == null) {
            return null;
        }
        if (effectiveTotal.compareTo(SIXTY) < 0) {
            return new BigDecimal("0.00");
        }
        BigDecimal point = effectiveTotal.subtract(FIFTY).divide(TEN, 2, RoundingMode.HALF_UP);
        return point.min(MAX_POINT);
    }

    /** GPA = Σ(绩点×学分)/Σ学分，同课重修取最高，HALF_UP 保留 2 位；空列表返回 0。 */
    public static BigDecimal gpaOf(List<GpaItem> items) {
        if (items == null || items.isEmpty()) {
            return new BigDecimal("0.00");
        }
        Map<Long, GpaItem> best = new HashMap<>();
        for (GpaItem item : items) {
            if (item == null || item.effectiveTotal() == null || item.credit() == null) {
                continue; // 未发布/未录全的成绩不参与 GPA
            }
            GpaItem current = best.get(item.courseId());
            if (current == null || item.effectiveTotal().compareTo(current.effectiveTotal()) > 0) {
                best.put(item.courseId(), item);
            }
        }
        BigDecimal weightedPoints = BigDecimal.ZERO;
        BigDecimal totalCredits = BigDecimal.ZERO;
        for (GpaItem item : best.values()) {
            BigDecimal point = pointOf(item.effectiveTotal());
            weightedPoints = weightedPoints.add(point.multiply(item.credit()));
            totalCredits = totalCredits.add(item.credit());
        }
        if (totalCredits.compareTo(BigDecimal.ZERO) == 0) {
            return new BigDecimal("0.00");
        }
        return weightedPoints.divide(totalCredits, 2, RoundingMode.HALF_UP);
    }
}
