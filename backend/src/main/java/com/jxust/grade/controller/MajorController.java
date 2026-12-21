package com.jxust.grade.controller;

import com.jxust.grade.common.PageResult;
import com.jxust.grade.common.Result;
import com.jxust.grade.dto.MajorForm;
import com.jxust.grade.entity.Major;
import com.jxust.grade.service.MajorService;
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

/** 专业管理接口（仅 ADMIN）。 */
@RestController
@RequestMapping("/api/majors")
@PreAuthorize("hasRole('ADMIN')")
public class MajorController {

    private final MajorService majorService;

    public MajorController(MajorService majorService) {
        this.majorService = majorService;
    }

    @GetMapping
    public Result<PageResult<Major>> page(@RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "10") int size,
                                                   @RequestParam(required = false) String keyword) {
        return Result.ok(majorService.page(page, size, keyword));
    }

    @PostMapping
    public Result<Major> create(@Valid @RequestBody MajorForm form) {
        return Result.ok(majorService.create(form));
    }

    @PutMapping("/{id}")
    public Result<Major> update(@PathVariable Long id, @Valid @RequestBody MajorForm form) {
        return Result.ok(majorService.update(id, form));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        majorService.delete(id);
        return Result.ok();
    }
}
