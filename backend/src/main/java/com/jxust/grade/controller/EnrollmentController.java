package com.jxust.grade.controller;

import com.jxust.grade.common.Log;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.common.Result;
import com.jxust.grade.dto.EnrollRequest;
import com.jxust.grade.dto.EnrollmentView;
import com.jxust.grade.dto.ScheduleView;
import com.jxust.grade.entity.Enrollment;
import com.jxust.grade.security.CurrentStudentResolver;
import com.jxust.grade.security.LoginUser;
import com.jxust.grade.service.EnrollmentService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 选课：学生端点一律取当前登录学生 id；管理分页 ADMIN/TEACHER（教师限本人班）。 */
@RestController
@RequestMapping("/api/enrollments")
public class EnrollmentController {

    private final EnrollmentService enrollmentService;
    private final CurrentStudentResolver currentStudentResolver;

    public EnrollmentController(EnrollmentService enrollmentService,
                                CurrentStudentResolver currentStudentResolver) {
        this.enrollmentService = enrollmentService;
        this.currentStudentResolver = currentStudentResolver;
    }

    @PostMapping
    @Log(module = "选课管理", action = "学生选课")
    @PreAuthorize("hasRole('STUDENT')")
    public Result<Enrollment> select(@Valid @RequestBody EnrollRequest request,
                                     @AuthenticationPrincipal LoginUser user) {
        return Result.ok(enrollmentService.select(currentStudentResolver.resolve(user),
                request.teachingClassId()));
    }

    @DeleteMapping("/{id}")
    @Log(module = "选课管理", action = "学生退课")
    @PreAuthorize("hasRole('STUDENT')")
    public Result<Void> withdraw(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        enrollmentService.withdraw(currentStudentResolver.resolve(user), id);
        return Result.ok();
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    public Result<List<EnrollmentView>> my(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(enrollmentService.myEnrollments(currentStudentResolver.resolve(user)));
    }

    @GetMapping("/schedule")
    @PreAuthorize("hasRole('STUDENT')")
    public Result<ScheduleView> schedule(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(enrollmentService.schedule(currentStudentResolver.resolve(user)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    public Result<PageResult<EnrollmentView>> page(@RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "10") int size,
                                                   @RequestParam(required = false) Long teachingClassId,
                                                   @RequestParam(required = false) Long studentId,
                                                   @AuthenticationPrincipal LoginUser user) {
        return Result.ok(enrollmentService.pageForUser(page, size, teachingClassId, studentId, user));
    }
}
