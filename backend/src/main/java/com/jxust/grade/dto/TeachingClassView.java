package com.jxust.grade.dto;

import java.math.BigDecimal;

/** 教学班管理视图（ADMIN 分页），附课程/教师/学期名称与已选人数。 */
public record TeachingClassView(
        Long id,
        Long courseId,
        String courseName,
        String courseCode,
        BigDecimal credit,
        String category,
        Long teacherId,
        String teacherName,
        Long semesterId,
        String semesterName,
        Integer capacity,
        Long selectedCount,
        Integer dayOfWeek,
        Integer startSection,
        Integer endSection,
        String weeks,
        String location,
        String status) {
}