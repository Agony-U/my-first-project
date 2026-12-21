package com.jxust.grade.dto;

/** 导出文件：文件名（含 .xlsx）+ xlsx 字节内容。控制器据此设置 Content-Disposition 与字节流响应。 */
public record ExportFile(String filename, byte[] content) {
}