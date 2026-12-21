package com.jxust.grade.dto.stats;

import java.util.List;

/** 班级统计（ADMIN）：学生 GPA 排名 + 该班学生已发布成绩分数分布。 */
public record ClassStats(Long classId, String className, long studentCount, List<StudentRankItem> ranking, List<BucketCount> distribution) {
}