package com.jxust.grade.dto.stats;

import java.math.BigDecimal;
import java.util.List;

/** 学生本人统计：GPA/已获学分/班级排名/专业排名/各学期 GPA 趋势。排名 1 起，GPA 降序同分按学号升序。 */
public record StudentMeStats(BigDecimal gpa, BigDecimal earnedCredits, Long classRank, Long majorRank, List<SemesterTrend> semesterTrend) {
}