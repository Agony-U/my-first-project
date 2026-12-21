package com.jxust.grade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/** 成绩异议，字段与 sql/schema.sql 的 grade_appeal 表精确一致。grade_id UNIQUE：每条成绩限一条异议。 */
@TableName("grade_appeal")
public class GradeAppeal {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long gradeId;

    private Long studentId;

    private String reason;

    private String status;

    private String teacherOpinion;

    private String reply;

    private Long handlerId;

    private LocalDateTime createdAt;

    private LocalDateTime handledAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getGradeId() { return gradeId; }
    public void setGradeId(Long gradeId) { this.gradeId = gradeId; }

    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getTeacherOpinion() { return teacherOpinion; }
    public void setTeacherOpinion(String teacherOpinion) { this.teacherOpinion = teacherOpinion; }

    public String getReply() { return reply; }
    public void setReply(String reply) { this.reply = reply; }

    public Long getHandlerId() { return handlerId; }
    public void setHandlerId(Long handlerId) { this.handlerId = handlerId; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getHandledAt() { return handledAt; }
    public void setHandledAt(LocalDateTime handledAt) { this.handledAt = handledAt; }
}
