package com.jxust.grade.dto;

import java.time.LocalDateTime;

/** 选课记录视图：我的选课与管理分页共用，附学生/课程/教师/学期信息。 */
public record EnrollmentView(
        Long id,
        Long studentId,
        String studentNo,
        String studentName,
        Long teachingClassId,
        Long courseId,
        String courseName,
        String courseCode,
        String teacherName,
        Long semesterId,
        String semesterName,
        Integer dayOfWeek,
        Integer startSection,
        Integer endSection,
        String weeks,
        String location,
        String status,
        Integer isRetake,
        LocalDateTime selectedAt) {
}