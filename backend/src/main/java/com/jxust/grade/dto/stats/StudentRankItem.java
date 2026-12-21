package com.jxust.grade.dto.stats;

import java.math.BigDecimal;

/** 班级 GPA 排名行：rank 从 1 起，GPA 降序、同分按学号升序；earnedCredits 按 courseId 取最高 effectiveTotal>=60 计学分。 */
public record StudentRankItem(long rank, Long studentId, String studentNo, String name, BigDecimal gpa, BigDecimal earnedCredits) {
}