package com.jxust.grade.dto;

import java.math.BigDecimal;
import java.util.List;

/** 学生本人成绩：已发布成绩列表 + GPA + 排名（Task10 完善，当前占位 null）。 */
public record MyGradesView(List<GradeView> grades, BigDecimal gpa, Long classRank, Long majorRank) {
}
