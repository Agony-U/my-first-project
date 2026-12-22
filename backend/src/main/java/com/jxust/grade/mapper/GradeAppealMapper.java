package com.jxust.grade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jxust.grade.entity.GradeAppeal;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface GradeAppealMapper extends BaseMapper<GradeAppeal> {
    /** 在事务内锁定异议行，防止教师或教务并发重复处理。 */
    @Select("SELECT * FROM grade_appeal WHERE id = #{id} FOR UPDATE")
    GradeAppeal selectByIdForUpdate(@Param("id") Long id);
}
