package com.jxust.grade.dto.stats;

import java.math.BigDecimal;

/**
 * 学院统计（ADMIN）。avgScore=effectiveTotal 均值(2位)；passRate=及格率百分比(0-100,2位)；
 * avgGpa=该学院有已发布成绩学生的 GPA 均值(2位)。无已发布成绩时 avgScore/passRate/avgGpa 为 null。
 */
public record DepartmentStats(Long departmentId, String departmentName, long studentCount, long gradeCount,
                              BigDecimal avgScore, BigDecimal passRate, BigDecimal avgGpa) {
}