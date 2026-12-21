package com.jxust.grade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** 学期，字段与 sql/schema.sql 的 semester 表精确一致。 */
@TableName("semester")
public class Semester {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private java.time.LocalDate startDate;

    private java.time.LocalDate endDate;

    private java.time.LocalDateTime selectionStart;

    private java.time.LocalDateTime selectionEnd;

    private Integer isCurrent;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public java.time.LocalDate getStartDate() { return startDate; }
    public void setStartDate(java.time.LocalDate startDate) { this.startDate = startDate; }

    public java.time.LocalDate getEndDate() { return endDate; }
    public void setEndDate(java.time.LocalDate endDate) { this.endDate = endDate; }

    public java.time.LocalDateTime getSelectionStart() { return selectionStart; }
    public void setSelectionStart(java.time.LocalDateTime selectionStart) { this.selectionStart = selectionStart; }

    public java.time.LocalDateTime getSelectionEnd() { return selectionEnd; }
    public void setSelectionEnd(java.time.LocalDateTime selectionEnd) { this.selectionEnd = selectionEnd; }

    public Integer getIsCurrent() { return isCurrent; }
    public void setIsCurrent(Integer isCurrent) { this.isCurrent = isCurrent; }

}
