package com.jxust.grade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jxust.grade.entity.Student;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;


public interface StudentMapper extends BaseMapper<Student> {

    /** 选课记录数（enrollment 实体属后续任务，这里只做删除前引用计数）。 */
    @Select("SELECT COUNT(*) FROM enrollment WHERE student_id = #{studentId}")
    long countEnrollments(@Param("studentId") Long studentId);

    @Select("SELECT COUNT(*) FROM grade_appeal WHERE student_id = #{studentId}")
    long countAppeals(@Param("studentId") Long studentId);
}
