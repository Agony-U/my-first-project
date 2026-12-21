package com.jxust.grade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jxust.grade.entity.Semester;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;


public interface SemesterMapper extends BaseMapper<Semester> {

    @Select("SELECT COUNT(*) FROM teaching_class WHERE semester_id = #{semesterId}")
    long countTeachingClasses(@Param("semesterId") Long semesterId);
}
