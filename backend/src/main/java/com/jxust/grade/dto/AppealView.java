package com.jxust.grade.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 异议视图：异议本体 + 学生/课程/成绩冗余信息，含改分预填所需的课程权重与原分项。 */
public record AppealView(
        Long id, Long gradeId, Long studentId, String studentNo, String studentName,
        Long courseId, String courseName, BigDecimal totalScore,
        BigDecimal usualScore, BigDecimal experimentScore, BigDecimal finalScore,
        Integer usualWeight, Integer experimentWeight, Integer finalWeight,
        String reason, String status, String teacherOpinion, String reply, Long handlerId,
        LocalDateTime createdAt, LocalDateTime handledAt) {
}
