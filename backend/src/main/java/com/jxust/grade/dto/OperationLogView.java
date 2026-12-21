package com.jxust.grade.dto;

import java.time.LocalDateTime;

/** 操作日志视图（ADMIN 分页），附操作人姓名（sys_user.real_name）。 */
public record OperationLogView(
        Long id, Long operatorId, String operatorName, String module, String action,
        String detail, String ip, LocalDateTime createdAt) {
}