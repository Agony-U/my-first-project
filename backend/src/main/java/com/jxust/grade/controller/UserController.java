package com.jxust.grade.controller;

import com.jxust.grade.common.Log;
import com.jxust.grade.common.Result;
import com.jxust.grade.dto.ChangePasswordRequest;
import com.jxust.grade.security.LoginUser;
import com.jxust.grade.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final AuthService authService;

    public UserController(AuthService authService) {
        this.authService = authService;
    }

    @PutMapping("/password")
    public Result<Void> changePassword(@AuthenticationPrincipal LoginUser user,
                                       @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(user.id(), request.oldPassword(), request.newPassword());
        return Result.ok();
    }

    /** 管理员帮助忘记密码的用户恢复初始密码 123456；记录审计日志（不记录密码）。 */
    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    @Log(module = "用户管理", action = "重置登录密码")
    public Result<Void> resetPassword(@PathVariable Long id) {
        authService.resetPassword(id);
        return Result.ok();
    }
}
