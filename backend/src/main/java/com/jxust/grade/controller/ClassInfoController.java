package com.jxust.grade.controller;

import com.jxust.grade.common.PageResult;
import com.jxust.grade.common.Result;
import com.jxust.grade.dto.ClassForm;
import com.jxust.grade.entity.ClassInfo;
import com.jxust.grade.service.ClassService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 班级管理接口（仅 ADMIN）。 */
@RestController
@RequestMapping("/api/classes")
@PreAuthorize("hasRole('ADMIN')")
public class ClassInfoController {

    private final ClassService classService;

    public ClassInfoController(ClassService classService) {
        this.classService = classService;
    }

    @GetMapping
    public Result<PageResult<ClassInfo>> page(@RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "10") int size,
                                                   @RequestParam(required = false) String keyword) {
        return Result.ok(classService.page(page, size, keyword));
    }

    @PostMapping
    public Result<ClassInfo> create(@Valid @RequestBody ClassForm form) {
        return Result.ok(classService.create(form));
    }

    @PutMapping("/{id}")
    public Result<ClassInfo> update(@PathVariable Long id, @Valid @RequestBody ClassForm form) {
        return Result.ok(classService.update(id, form));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        classService.delete(id);
        return Result.ok();
    }
}
