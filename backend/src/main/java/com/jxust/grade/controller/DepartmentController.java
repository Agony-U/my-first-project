package com.jxust.grade.controller;

import com.jxust.grade.common.PageResult;
import com.jxust.grade.common.Result;
import com.jxust.grade.dto.DepartmentForm;
import com.jxust.grade.entity.Department;
import com.jxust.grade.service.DepartmentService;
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

/** 学院管理接口（仅 ADMIN）。 */
@RestController
@RequestMapping("/api/departments")
@PreAuthorize("hasRole('ADMIN')")
public class DepartmentController {

    private final DepartmentService departmentService;

    public DepartmentController(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    @GetMapping
    public Result<PageResult<Department>> page(@RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "10") int size,
                                                   @RequestParam(required = false) String keyword) {
        return Result.ok(departmentService.page(page, size, keyword));
    }

    @PostMapping
    public Result<Department> create(@Valid @RequestBody DepartmentForm form) {
        return Result.ok(departmentService.create(form));
    }

    @PutMapping("/{id}")
    public Result<Department> update(@PathVariable Long id, @Valid @RequestBody DepartmentForm form) {
        return Result.ok(departmentService.update(id, form));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        departmentService.delete(id);
        return Result.ok();
    }
}
