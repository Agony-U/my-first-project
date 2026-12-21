package com.jxust.grade.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 成绩视图：成绩本体 + 学生/课程/教学班冗余信息 + 补考折算后的 effective 总分与绩点。 */
public record GradeView(
        Long id, Long enrollmentId, Long studentId, String studentNo, String studentName,
        Long teachingClassId, Long courseId, String courseCode, String courseName, BigDecimal credit,
        BigDecimal usualScore, BigDecimal experimentScore, BigDecimal finalScore,
        BigDecimal totalScore, BigDecimal gradePoint, BigDecimal effectiveTotal, BigDecimal effectivePoint,
        String status, String rejectReason, BigDecimal makeupScore, Integer isMakeupPassed, Integer isRetake,
        LocalDateTime submittedAt, LocalDateTime publishedAt) {
}
