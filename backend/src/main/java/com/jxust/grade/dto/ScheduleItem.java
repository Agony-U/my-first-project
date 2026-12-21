package com.jxust.grade.dto;

/** 课表网格单元：星期几 + 节次区间。 */
public record ScheduleItem(
        Long enrollmentId,
        Long teachingClassId,
        String courseName,
        String teacherName,
        Integer dayOfWeek,
        Integer startSection,
        Integer endSection,
        String weeks,
        String location) {
}