package com.jxust.grade.dto;

import java.math.BigDecimal;

/** 学生可选教学班视图：附已选人数与 已选/冲突/归属符合/满员 标记。 */
public record AvailableClassView(
        Long id,
        Long courseId,
        String courseName,
        String courseCode,
        BigDecimal credit,
        String category,
        Long teacherId,
        String teacherName,
        Integer capacity,
        Long selectedCount,
        Integer dayOfWeek,
        Integer startSection,
        Integer endSection,
        String weeks,
        String location,
        String status,
        boolean enrolled,
        boolean conflict,
        boolean eligible,
        boolean full) {
}