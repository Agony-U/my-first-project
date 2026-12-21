package com.jxust.grade.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 异议视图：异议本体 + 学生/课程/成绩冗余信息。 */
public record AppealView(
        Long id, Long gradeId, Long studentId, String studentNo, String studentName,
        String courseName, BigDecimal totalScore,
        String reason, String status, String teacherOpinion, String reply, Long handlerId,
        LocalDateTime createdAt, LocalDateTime handledAt) {
}
