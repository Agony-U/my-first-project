package com.jxust.grade.service;

import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.ScoreInput;
import com.jxust.grade.entity.Course;
import com.jxust.grade.entity.Grade;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** GradeCalc 纯静态计算单元测试：合成/四舍五入/绩点/补考/GPA，规则见设计文档 §6。 */
class GradeCalcTest {

    private static Course course(int usualWeight, int experimentWeight, int finalWeight) {
        Course c = new Course();
        c.setId(1L);
        c.setUsualWeight(usualWeight);
        c.setExperimentWeight(experimentWeight);
        c.setFinalWeight(finalWeight);
        return c;
    }

    private static Grade grade(String total, String makeup) {
        Grade g = new Grade();
        g.setTotalScore(total == null ? null : new BigDecimal(total));
        g.setMakeupScore(makeup == null ? null : new BigDecimal(makeup));
        return g;
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void totalRoundsHalfUpToOneDecimal() {
        // 89.95 → 90.0（HALF_UP 保留 1 位）
        BigDecimal total = GradeCalc.totalOf(new ScoreInput(null, null, bd("89.95")), course(0, 0, 100));
        assertThat(total).isEqualByComparingTo("90.0");
        assertThat(total.scale()).isEqualTo(1);
    }

    @Test
    void totalWeightedSum() {
        // 85×20% + 90×20% + 88×60% = 17 + 18 + 52.8 = 87.8
        BigDecimal total = GradeCalc.totalOf(new ScoreInput(bd("85"), bd("90"), bd("88")), course(20, 20, 60));
        assertThat(total).isEqualByComparingTo("87.8");
    }

    @Test
    void totalBelowSixtyRoundsDownAndPointZero() {
        // 59.94 → 59.9，仍不及格，绩点 0
        BigDecimal total = GradeCalc.totalOf(new ScoreInput(null, null, bd("59.94")), course(0, 0, 100));
        assertThat(total).isEqualByComparingTo("59.9");
        assertThat(GradeCalc.pointOf(total)).isEqualByComparingTo("0");
    }

    @Test
    void pointBoundaries() {
        assertThat(GradeCalc.pointOf(bd("60"))).isEqualByComparingTo("1.0");
        assertThat(GradeCalc.pointOf(bd("95"))).isEqualByComparingTo("4.5");
        assertThat(GradeCalc.pointOf(bd("100"))).isEqualByComparingTo("5.0");
        assertThat(GradeCalc.pointOf(bd("59.9"))).isEqualByComparingTo("0");
        assertThat(GradeCalc.pointOf(null)).isNull();
    }

    @Test
    void totalRejectsOutOfRangeScore() {
        assertThatThrownBy(() -> GradeCalc.totalOf(new ScoreInput(null, null, bd("105")), course(0, 0, 100)))
                .isInstanceOf(BizException.class)
                .hasMessage("成绩必须在0到100之间");
        assertThatThrownBy(() -> GradeCalc.totalOf(new ScoreInput(bd("-1"), null, bd("80")), course(20, 0, 80)))
                .isInstanceOf(BizException.class)
                .hasMessage("成绩必须在0到100之间");
        // 权重为 0 的项若给了分数同样校验范围
        assertThatThrownBy(() -> GradeCalc.totalOf(new ScoreInput(bd("105"), null, bd("80")), course(0, 0, 100)))
                .isInstanceOf(BizException.class);
    }

    @Test
    void totalReturnsNullWhenRequiredScoreMissing() {
        // 权重>0 的项缺分数 → 草稿未录全，返回 null
        assertThat(GradeCalc.totalOf(new ScoreInput(bd("85"), bd("90"), null), course(20, 20, 60))).isNull();
        assertThat(GradeCalc.totalOf(new ScoreInput(null, null, null), course(20, 20, 60))).isNull();
    }

    @Test
    void zeroWeightItemMayBeNullAndIsIgnored() {
        // 平时权重 0：免填(null)合法；即便给了分也不计入总分
        BigDecimal total = GradeCalc.totalOf(new ScoreInput(null, bd("80"), bd("90")), course(0, 20, 80));
        assertThat(total).isEqualByComparingTo("88.0");
        BigDecimal withZeroWeightScore = GradeCalc.totalOf(new ScoreInput(bd("10"), bd("80"), bd("90")), course(0, 20, 80));
        assertThat(withZeroWeightScore).isEqualByComparingTo("88.0");
    }

    @Test
    void effectiveTotalMakeupPassedCountsAsSixty() {
        assertThat(GradeCalc.effectiveTotal(grade("50", "70"))).isEqualByComparingTo("60");
        assertThat(GradeCalc.effectiveTotal(grade("50", "60"))).isEqualByComparingTo("60");
        // 补考未过保留原总分
        assertThat(GradeCalc.effectiveTotal(grade("50", "59"))).isEqualByComparingTo("50");
        assertThat(GradeCalc.effectiveTotal(grade("50", null))).isEqualByComparingTo("50");
        // 及格成绩不受补考字段影响
        assertThat(GradeCalc.effectiveTotal(grade("80", null))).isEqualByComparingTo("80");
    }

    @Test
    void effectiveTotalJudgedByScoreNotFlag() {
        // 不变式以 makeup_score>=60 为准（与 Task6 countFailedPublished SQL 判据一致）
        Grade g = grade("50", "70");
        g.setIsMakeupPassed(0);
        assertThat(GradeCalc.effectiveTotal(g)).isEqualByComparingTo("60");
    }

    @Test
    void effectiveTotalPrefersPassedOriginalOverMakeupSixty() {
        // 修复轮 Minor#4：补考通过后教务改分把原总分抬到>=60，更正后的高分优先于补考60
        assertThat(GradeCalc.effectiveTotal(grade("80", "70"))).isEqualByComparingTo("80");
        assertThat(GradeCalc.effectiveTotal(grade("60", "70"))).isEqualByComparingTo("60");
        // 原总分仍不及格时补考过按60记（既有口径不变）
        assertThat(GradeCalc.effectiveTotal(grade("59.9", "70"))).isEqualByComparingTo("60");
    }

    @Test
    void makeupPassedPointIsOne() {
        Grade g = grade("50", "70");
        assertThat(GradeCalc.pointOf(GradeCalc.effectiveTotal(g))).isEqualByComparingTo("1.0");
    }

    @Test
    void gpaTakesHighestPerCourse() {
        // 同课重修 55 与 80 取 80（绩点3.0×2学分），另一门 90（4.0×3学分）→ (6+12)/5 = 3.60
        List<GradeCalc.GpaItem> items = List.of(
                new GradeCalc.GpaItem(1L, bd("55"), bd("2")),
                new GradeCalc.GpaItem(1L, bd("80"), bd("2")),
                new GradeCalc.GpaItem(2L, bd("90"), bd("3")));
        assertThat(GradeCalc.gpaOf(items)).isEqualByComparingTo("3.60");
    }

    @Test
    void gpaFailedCourseCreditStillInDenominator() {
        // 不及格绩点 0 但学分计入分母：(0×2 + 4×3)/5 = 2.40
        List<GradeCalc.GpaItem> items = List.of(
                new GradeCalc.GpaItem(1L, bd("55"), bd("2")),
                new GradeCalc.GpaItem(2L, bd("90"), bd("3")));
        assertThat(GradeCalc.gpaOf(items)).isEqualByComparingTo("2.40");
    }

    @Test
    void gpaEmptyListIsZero() {
        assertThat(GradeCalc.gpaOf(List.of())).isEqualByComparingTo("0");
        assertThat(GradeCalc.gpaOf(null)).isEqualByComparingTo("0");
    }

    @Test
    void gpaSkipsNullEffectiveTotal() {
        // 未发布/未录全的成绩不参与 GPA
        List<GradeCalc.GpaItem> items = List.of(
                new GradeCalc.GpaItem(1L, null, bd("2")),
                new GradeCalc.GpaItem(2L, bd("90"), bd("3")));
        assertThat(GradeCalc.gpaOf(items)).isEqualByComparingTo("4.00");
    }

    @Test
    void gpaMakeupPassedCountsAsSixty() {
        List<GradeCalc.GpaItem> items = List.of(new GradeCalc.GpaItem(1L, bd("60.0"), bd("2")));
        assertThat(GradeCalc.gpaOf(items)).isEqualByComparingTo("1.00");
    }
}
