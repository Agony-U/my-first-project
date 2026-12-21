package com.jxust.grade.dto.stats;

import java.math.BigDecimal;

/** 学期 GPA 点：学生本人趋势为该学期 GPA；ADMIN 全校趋势为该学期各生 GPA 的均值(2位)。仅含有已发布成绩的学期，按 semesterId 升序。 */
public record SemesterTrend(Long semesterId, String semesterName, BigDecimal gpa) {
}
