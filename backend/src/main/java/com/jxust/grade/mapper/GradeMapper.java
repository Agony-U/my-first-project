package com.jxust.grade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jxust.grade.entity.Grade;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface GradeMapper extends BaseMapper<Grade> {
    /** 在事务内锁定成绩行，用于串行化提交、审核与改分等状态迁移。 */
    @Select("SELECT * FROM grade WHERE id = #{id} FOR UPDATE")
    Grade selectByIdForUpdate(@Param("id") Long id);
}
