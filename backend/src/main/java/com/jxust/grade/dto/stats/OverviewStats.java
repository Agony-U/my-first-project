package com.jxust.grade.dto.stats;

/** 仪表盘概览计数（ADMIN）。currentSemesterSelectedCount=当前学期 SELECTED 选课数。 */
public record OverviewStats(long studentCount, long teacherCount, long courseCount, long teachingClassCount,
                            long currentSemesterSelectedCount, long submittedGradeCount, long pendingAppealCount) {
}