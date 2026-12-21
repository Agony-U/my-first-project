package com.jxust.grade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jxust.grade.entity.Enrollment;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface EnrollmentMapper extends BaseMapper<Enrollment> {

    /**
     * 重修判定：该生同 course_id 的历史成绩中，已发布(PUBLISHED)且总评不及格、
     * 补考也未通过（无补考成绩或补考<60）的记录数。grade 完整 CRUD 属 Task8，此处只读。
     */
    @Select("SELECT COUNT(*) FROM grade g "
            + "JOIN enrollment e ON g.enrollment_id = e.id "
            + "JOIN teaching_class tc ON e.teaching_class_id = tc.id "
            + "WHERE e.student_id = #{studentId} AND tc.course_id = #{courseId} "
            + "AND g.status = 'PUBLISHED' AND g.total_score < 60 "
            + "AND (g.makeup_score IS NULL OR g.makeup_score < 60)")
    long countFailedPublished(@Param("studentId") Long studentId, @Param("courseId") Long courseId);

    /** 退选校验用：该选课记录对应成绩的状态；无成绩返回 null。grade.enrollment_id 唯一。 */
    @Select("SELECT status FROM grade WHERE enrollment_id = #{enrollmentId}")
    String findGradeStatus(@Param("enrollmentId") Long enrollmentId);

    /** Task10 概览：当前学期(is_current=1) SELECTED 选课数。join enrollment→teaching_class→semester。 */
    @Select("SELECT COUNT(*) FROM enrollment e "
            + "JOIN teaching_class tc ON e.teaching_class_id = tc.id "
            + "JOIN semester s ON tc.semester_id = s.id "
            + "WHERE s.is_current = 1 AND e.status = 'SELECTED'")
    long countCurrentSemesterSelected();
}