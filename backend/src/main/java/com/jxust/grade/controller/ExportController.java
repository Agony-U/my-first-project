package com.jxust.grade.controller;

import com.jxust.grade.dto.ExportFile;
import com.jxust.grade.security.LoginUser;
import com.jxust.grade.service.ExportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Excel 导出（Task10）：班级成绩表 ADMIN 或 TEACHER（本人班，服务层 403）；个人成绩单仅 STUDENT 本人。
 * 响应体为 xlsx 字节流（非 Result JSON）；Content-Disposition 用 RFC 5987 filename*=UTF-8'' 编码中文文件名。
 */
@RestController
@RequestMapping("/api/exports")
public class ExportController {

    private static final String XLSX_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final ExportService exportService;

    public ExportController(ExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping("/grades")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    public ResponseEntity<byte[]> grades(@AuthenticationPrincipal LoginUser user, @RequestParam Long teachingClassId) {
        return xlsx(exportService.classGrades(user, teachingClassId));
    }

    @GetMapping("/transcript")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<byte[]> transcript(@AuthenticationPrincipal LoginUser user) {
        return xlsx(exportService.transcript(user));
    }

    private ResponseEntity<byte[]> xlsx(ExportFile file) {
        String encoded = URLEncoder.encode(file.filename(), StandardCharsets.UTF_8).replace("+", "%20");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(XLSX_MEDIA_TYPE));
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded);
        return new ResponseEntity<>(file.content(), headers, HttpStatus.OK);
    }
}