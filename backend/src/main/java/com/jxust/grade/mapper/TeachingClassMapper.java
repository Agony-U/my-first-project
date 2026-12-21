package com.jxust.grade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jxust.grade.entity.TeachingClass;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface TeachingClassMapper extends BaseMapper<TeachingClass> {

    /** 事务内行锁读教学班：并发同班 select 串行化，防容量预检竞态超卖（Task12）。 */
    @Select("SELECT * FROM teaching_class WHERE id = #{id} FOR UPDATE")
    TeachingClass selectByIdForUpdate(@Param("id") Long id);
}
