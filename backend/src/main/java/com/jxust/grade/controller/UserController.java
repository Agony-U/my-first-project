package com.jxust.grade.controller;

import com.jxust.grade.common.Result;
import com.jxust.grade.dto.ChangePasswordRequest;
import com.jxust.grade.security.LoginUser;
import com.jxust.grade.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
}
