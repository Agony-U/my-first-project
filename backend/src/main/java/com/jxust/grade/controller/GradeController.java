package com.jxust.grade.controller;

import com.jxust.grade.common.Log;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.common.Result;
import com.jxust.grade.dto.ChangeRequest;
import com.jxust.grade.dto.GradeView;
import com.jxust.grade.dto.MakeupRequest;
import com.jxust.grade.dto.MyGradesView;
import com.jxust.grade.dto.ReviewRequest;
import com.jxust.grade.dto.ScoreInput;
import com.jxust.grade.entity.Grade;
import com.jxust.grade.security.CurrentStudentResolver;
import com.jxust.grade.security.LoginUser;
import com.jxust.grade.service.GradeService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 成绩：教师录草稿/提交/补考限本人班（服务层强制）；审核/改分仅 ADMIN；学生 /my 仅本人已发布成绩+GPA。 */
@RestController
@RequestMapping("/api/grades")
public class GradeController {

    private final GradeService gradeService;
    private final CurrentStudentResolver currentStudentResolver;

    public GradeController(GradeService gradeService, CurrentStudentResolver currentStudentResolver) {
        this.gradeService = gradeService;
        this.currentStudentResolver = currentStudentResolver;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<PageResult<GradeView>> page(@AuthenticationPrincipal LoginUser user,
                                              @RequestParam(required = false) Long teachingClassId,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(defaultValue = "1") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        return Result.ok(gradeService.pageForUser(user, teachingClassId, status, page, size));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    public Result<MyGradesView> my(@AuthenticationPrincipal LoginUser user) {
        Long studentId = currentStudentResolver.resolve(user);
        return Result.ok(gradeService.myGrades(studentId));
    }

    @PutMapping("/{id}")
    @Log(module = "成绩管理", action = "保存成绩草稿")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Grade> saveDraft(@AuthenticationPrincipal LoginUser user,
                                   @PathVariable Long id, @RequestBody ScoreInput input) {
        return Result.ok(gradeService.saveDraft(user.id(), id, input));
    }

    @PostMapping("/{id}/submit")
    @Log(module = "成绩管理", action = "提交成绩")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Grade> submit(@AuthenticationPrincipal LoginUser user, @PathVariable Long id) {
        return Result.ok(gradeService.submit(user.id(), id));
    }

    @PostMapping("/{id}/review")
    @Log(module = "成绩管理", action = "审核成绩")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Grade> review(@AuthenticationPrincipal LoginUser user, @PathVariable Long id,
                                @Valid @RequestBody ReviewRequest request) {
        return Result.ok(gradeService.review(user.id(), id, request.approved(), request.rejectReason()));
    }

    @PostMapping("/{id}/change")
    @Log(module = "成绩管理", action = "修改已发布成绩")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Grade> change(@AuthenticationPrincipal LoginUser user, @PathVariable Long id,
                                @Valid @RequestBody ChangeRequest request) {
        ScoreInput input = new ScoreInput(request.usualScore(), request.experimentScore(), request.finalScore());
        return Result.ok(gradeService.changePublished(user.id(), id, input, request.reason()));
    }

    @PostMapping("/{id}/makeup")
    @Log(module = "成绩管理", action = "录入补考成绩")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Grade> makeup(@AuthenticationPrincipal LoginUser user, @PathVariable Long id,
                                @Valid @RequestBody MakeupRequest request) {
        return Result.ok(gradeService.enterMakeup(user.id(), id, request.makeupScore()));
    }
}
