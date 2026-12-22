package com.jxust.grade.controller;

import com.jxust.grade.common.Log;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.common.Result;
import com.jxust.grade.dto.AdminHandleRequest;
import com.jxust.grade.dto.AppealRequest;
import com.jxust.grade.dto.AppealView;
import com.jxust.grade.dto.ScoreInput;
import com.jxust.grade.dto.TeacherHandleRequest;
import com.jxust.grade.entity.GradeAppeal;
import com.jxust.grade.security.LoginUser;
import com.jxust.grade.service.AppealService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 成绩异议端点。学生提出/教师处理/教务处理，数据隔离在 AppealService 内强制。 */
@RestController
@RequestMapping("/api/appeals")
public class AppealController {

    private final AppealService appealService;

    public AppealController(AppealService appealService) {
        this.appealService = appealService;
    }

    @PostMapping
    @Log(module = "成绩异议", action = "学生提出异议")
    @PreAuthorize("hasRole('STUDENT')")
    public Result<GradeAppeal> create(@AuthenticationPrincipal LoginUser user,
                                      @Valid @RequestBody AppealRequest request) {
        return Result.ok(appealService.create(user.id(), request.gradeId(), request.reason()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<PageResult<AppealView>> page(@AuthenticationPrincipal LoginUser user,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "10") int size) {
        return Result.ok(appealService.pageForUser(user, status, page, size));
    }

    @PostMapping("/{id}/teacher-handle")
    @Log(module = "成绩异议", action = "教师处理异议")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<GradeAppeal> teacherHandle(@AuthenticationPrincipal LoginUser user,
                                             @PathVariable Long id,
                                             @Valid @RequestBody TeacherHandleRequest request) {
        return Result.ok(appealService.teacherHandle(user.id(), id, request.reject(), request.text()));
    }

    @PostMapping("/{id}/admin-handle")
    @Log(module = "成绩异议", action = "教务处理异议")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<GradeAppeal> adminHandle(@AuthenticationPrincipal LoginUser user,
                                           @PathVariable Long id,
                                           @Valid @RequestBody AdminHandleRequest request) {
        return Result.ok(appealService.adminHandle(user.id(), id, request.accept(), request.reply(),
                new ScoreInput(request.usualScore(), request.experimentScore(), request.finalScore())));
    }
}
