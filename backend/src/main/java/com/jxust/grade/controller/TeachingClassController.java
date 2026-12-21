package com.jxust.grade.controller;

import com.jxust.grade.common.PageResult;
import com.jxust.grade.common.Result;
import com.jxust.grade.dto.AvailableClassView;
import com.jxust.grade.dto.TeachingClassForm;
import com.jxust.grade.dto.TeachingClassView;
import com.jxust.grade.entity.TeachingClass;
import com.jxust.grade.security.CurrentStudentResolver;
import com.jxust.grade.security.LoginUser;
import com.jxust.grade.service.TeachingClassService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 教学班：CRUD 仅 ADMIN；/available 仅 STUDENT（当前学期可选列表）。 */
@RestController
@RequestMapping("/api/teaching-classes")
public class TeachingClassController {

    private final TeachingClassService teachingClassService;
    private final CurrentStudentResolver currentStudentResolver;

    public TeachingClassController(TeachingClassService teachingClassService,
                                   CurrentStudentResolver currentStudentResolver) {
        this.teachingClassService = teachingClassService;
        this.currentStudentResolver = currentStudentResolver;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Result<PageResult<TeachingClassView>> page(@RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "10") int size,
                                                      @RequestParam(required = false) Long semesterId) {
        return Result.ok(teachingClassService.page(page, size, semesterId));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Result<TeachingClass> create(@Valid @RequestBody TeachingClassForm form) {
        return Result.ok(teachingClassService.create(form));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<TeachingClass> update(@PathVariable Long id, @Valid @RequestBody TeachingClassForm form) {
        return Result.ok(teachingClassService.update(id, form));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        teachingClassService.delete(id);
        return Result.ok();
    }

    @GetMapping("/available")
    @PreAuthorize("hasRole('STUDENT')")
    public Result<List<AvailableClassView>> available(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(teachingClassService.available(currentStudentResolver.resolve(user)));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<List<TeachingClassView>> my(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(teachingClassService.myClasses(user.id()));
    }
}
