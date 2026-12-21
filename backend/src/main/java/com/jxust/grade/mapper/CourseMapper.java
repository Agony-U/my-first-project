package com.jxust.grade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jxust.grade.entity.Course;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;


public interface CourseMapper extends BaseMapper<Course> {

    @Select("SELECT COUNT(*) FROM teaching_class WHERE course_id = #{courseId}")
    long countTeachingClasses(@Param("courseId") Long courseId);
}
