package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 学生提出异议：仅本人已发布成绩，每成绩限一条。 */
public record AppealRequest(@NotNull(message = "成绩id不能为空") Long gradeId,
                            @NotBlank(message = "异议理由不能为空")
                            @Size(max = 500, message = "异议理由不能超过500字") String reason) {
}
