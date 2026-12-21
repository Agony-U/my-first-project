package com.jxust.grade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** 课程，字段与 sql/schema.sql 的 course 表精确一致。 */
@TableName("course")
public class Course {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;

    private String name;

    private java.math.BigDecimal credit;

    private Integer hours;

    private String category;

    private Long departmentId;

    private Integer usualWeight;

    private Integer experimentWeight;

    private Integer finalWeight;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public java.math.BigDecimal getCredit() { return credit; }
    public void setCredit(java.math.BigDecimal credit) { this.credit = credit; }

    public Integer getHours() { return hours; }
    public void setHours(Integer hours) { this.hours = hours; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public Long getDepartmentId() { return departmentId; }
    public void setDepartmentId(Long departmentId) { this.departmentId = departmentId; }

    public Integer getUsualWeight() { return usualWeight; }
    public void setUsualWeight(Integer usualWeight) { this.usualWeight = usualWeight; }

    public Integer getExperimentWeight() { return experimentWeight; }
    public void setExperimentWeight(Integer experimentWeight) { this.experimentWeight = experimentWeight; }

    public Integer getFinalWeight() { return finalWeight; }
    public void setFinalWeight(Integer finalWeight) { this.finalWeight = finalWeight; }

}
