package com.jxust.grade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "原密码不能为空") String oldPassword,
        // final-fix F7：长度与前端 MainLayout 改密表单 6-32 一致
        @NotBlank(message = "新密码不能为空") @Size(min = 6, max = 32, message = "新密码长度必须在6到32位之间") String newPassword) {
}
