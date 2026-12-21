package com.jxust.grade.dto.stats;

import java.math.BigDecimal;
import java.util.List;

/**
 * 教学班课程统计（ADMIN 或 TEACHER 本人班）。gradedCount=已发布成绩条数；avgScore(2位)；
 * passRate/excellentRate 为百分比(0-100,2位)；distribution 按 effectiveTotal 分桶。无成绩时 avgScore=null、率为 0.00。
 */
public record CourseStats(Long teachingClassId, Long courseId, String courseName, long gradedCount,
                          BigDecimal avgScore, BigDecimal passRate, BigDecimal excellentRate, List<BucketCount> distribution) {
}