package com.jxust.grade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 成绩，字段与 sql/schema.sql 的 grade 表精确一致。enrollment_id UNIQUE，一条选课至多一条成绩。 */
@TableName("grade")
public class Grade {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long enrollmentId;

    private BigDecimal usualScore;

    private BigDecimal experimentScore;

    private BigDecimal finalScore;

    private BigDecimal totalScore;

    private BigDecimal gradePoint;

    private String status;

    private String rejectReason;

    private BigDecimal makeupScore;

    private Integer isMakeupPassed;

    private LocalDateTime submittedAt;

    private LocalDateTime publishedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getEnrollmentId() { return enrollmentId; }
    public void setEnrollmentId(Long enrollmentId) { this.enrollmentId = enrollmentId; }

    public BigDecimal getUsualScore() { return usualScore; }
    public void setUsualScore(BigDecimal usualScore) { this.usualScore = usualScore; }

    public BigDecimal getExperimentScore() { return experimentScore; }
    public void setExperimentScore(BigDecimal experimentScore) { this.experimentScore = experimentScore; }

    public BigDecimal getFinalScore() { return finalScore; }
    public void setFinalScore(BigDecimal finalScore) { this.finalScore = finalScore; }

    public BigDecimal getTotalScore() { return totalScore; }
    public void setTotalScore(BigDecimal totalScore) { this.totalScore = totalScore; }

    public BigDecimal getGradePoint() { return gradePoint; }
    public void setGradePoint(BigDecimal gradePoint) { this.gradePoint = gradePoint; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }

    public BigDecimal getMakeupScore() { return makeupScore; }
    public void setMakeupScore(BigDecimal makeupScore) { this.makeupScore = makeupScore; }

    public Integer getIsMakeupPassed() { return isMakeupPassed; }
    public void setIsMakeupPassed(Integer isMakeupPassed) { this.isMakeupPassed = isMakeupPassed; }

    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }

    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }

}
