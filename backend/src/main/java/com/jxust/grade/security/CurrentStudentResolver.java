package com.jxust.grade.security;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.jxust.grade.common.BizException;
import com.jxust.grade.entity.Student;
import com.jxust.grade.mapper.StudentMapper;
import org.springframework.stereotype.Component;

/** 学生端点统一从当前登录用户解析学生档案 id，杜绝前端传 studentId 越权。 */
@Component
public class CurrentStudentResolver {

    private final StudentMapper studentMapper;

    public CurrentStudentResolver(StudentMapper studentMapper) {
        this.studentMapper = studentMapper;
    }

    public Long resolve(LoginUser user) {
        Student student = studentMapper.selectOne(
                new QueryWrapper<Student>().eq("user_id", user.id()));
        if (student == null) {
            throw new BizException("当前账号未绑定学生档案");
        }
        return student.getId();
    }
}