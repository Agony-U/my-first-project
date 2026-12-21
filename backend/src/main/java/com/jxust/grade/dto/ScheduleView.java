package com.jxust.grade.dto;

import java.util.List;

/** 当前学期课表：学期名 + 网格数据列表。 */
public record ScheduleView(String semesterName, List<ScheduleItem> items) {
}