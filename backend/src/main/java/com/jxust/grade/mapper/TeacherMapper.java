package com.jxust.grade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jxust.grade.entity.Teacher;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;


public interface TeacherMapper extends BaseMapper<Teacher> {

    @Select("SELECT COUNT(*) FROM teaching_class WHERE teacher_id = #{teacherId}")
    long countTeachingClasses(@Param("teacherId") Long teacherId);
}
