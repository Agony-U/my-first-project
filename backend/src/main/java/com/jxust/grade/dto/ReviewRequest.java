package com.jxust.grade.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 教务审核：通过或驳回（驳回必填理由，服务层校验）。 */
public record ReviewRequest(@NotNull(message = "审核结论不能为空") Boolean approved,
                            @Size(max = 255, message = "驳回理由不能超过255字") String rejectReason) {
}
