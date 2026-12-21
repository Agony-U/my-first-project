package com.jxust.grade.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 教师处理异议：驳回（必填答复）或认可转教务（必填意见，仍 PENDING）。 */
public record TeacherHandleRequest(@NotNull(message = "处理结论不能为空") Boolean reject,
                                   @Size(max = 500, message = "处理意见不能超过500字") String text) {
}
