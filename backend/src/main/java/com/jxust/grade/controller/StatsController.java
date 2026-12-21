package com.jxust.grade.controller;

import com.jxust.grade.common.Result;
import com.jxust.grade.dto.stats.ClassStats;
import com.jxust.grade.dto.stats.CourseStats;
import com.jxust.grade.dto.stats.DepartmentStats;
import com.jxust.grade.dto.stats.OverviewStats;
import com.jxust.grade.dto.stats.SemesterTrend;
import com.jxust.grade.dto.stats.StudentMeStats;
import com.jxust.grade.security.CurrentStudentResolver;
import com.jxust.grade.security.LoginUser;
import com.jxust.grade.service.StatsService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 统计端点（Task10）：概览/学院/班级/学期趋势仅 ADMIN；课程统计 ADMIN 或 TEACHER（本人班，服务层 403）；
 * 学生本人统计仅 STUDENT，studentId 由 CurrentStudentResolver 从登录态解析，杜绝前端传 id 越权。
 */
@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final StatsService statsService;
    private final CurrentStudentResolver currentStudentResolver;

    public StatsController(StatsService statsService, CurrentStudentResolver currentStudentResolver) {
        this.statsService = statsService;
        this.currentStudentResolver = currentStudentResolver;
    }

    @GetMapping("/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<OverviewStats> overview() {
        return Result.ok(statsService.overview());
    }

    @GetMapping("/by-department")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<DepartmentStats>> byDepartment() {
        return Result.ok(statsService.byDepartment());
    }

    @GetMapping("/by-class")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<ClassStats> byClass(@RequestParam Long classId) {
        return Result.ok(statsService.byClass(classId));
    }

    @GetMapping("/course")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    public Result<CourseStats> course(@AuthenticationPrincipal LoginUser user, @RequestParam Long teachingClassId) {
        return Result.ok(statsService.courseStats(user, teachingClassId));
    }

    @GetMapping("/student/me")
    @PreAuthorize("hasRole('STUDENT')")
    public Result<StudentMeStats> studentMe(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(statsService.studentMe(currentStudentResolver.resolve(user)));
    }

    @GetMapping("/semester-trend")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<SemesterTrend>> semesterTrend() {
        return Result.ok(statsService.semesterTrend());
    }
}