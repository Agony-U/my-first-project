package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.DepartmentForm;
import com.jxust.grade.entity.Course;
import com.jxust.grade.entity.Department;
import com.jxust.grade.entity.Major;
import com.jxust.grade.entity.Teacher;
import com.jxust.grade.mapper.CourseMapper;
import com.jxust.grade.mapper.DepartmentMapper;
import com.jxust.grade.mapper.MajorMapper;
import com.jxust.grade.mapper.TeacherMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 学院管理：编码唯一；删除前校验专业/教师/课程引用。 */
@Service
public class DepartmentService {

    private final DepartmentMapper departmentMapper;
    private final MajorMapper majorMapper;
    private final TeacherMapper teacherMapper;
    private final CourseMapper courseMapper;

    public DepartmentService(DepartmentMapper departmentMapper, MajorMapper majorMapper,
                             TeacherMapper teacherMapper, CourseMapper courseMapper) {
        this.departmentMapper = departmentMapper;
        this.majorMapper = majorMapper;
        this.teacherMapper = teacherMapper;
        this.courseMapper = courseMapper;
    }

    public PageResult<Department> page(int page, int size, String keyword) {
        QueryWrapper<Department> wrapper = new QueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like("code", keyword).or().like("name", keyword));
        }
        wrapper.orderByAsc("id");
        Page<Department> result = departmentMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), page, size);
    }

    public Department create(DepartmentForm form) {
        checkCodeUnique(form.code(), null);
        Department entity = new Department();
        entity.setCode(form.code());
        entity.setName(form.name());
        try {
            departmentMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    public Department update(Long id, DepartmentForm form) {
        Department entity = getOrThrow(id);
        checkCodeUnique(form.code(), id);
        entity.setCode(form.code());
        entity.setName(form.name());
        try {
            departmentMapper.updateById(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    public void delete(Long id) {
        getOrThrow(id);
        boolean referenced = majorMapper.selectCount(new QueryWrapper<Major>().eq("department_id", id)) > 0
                || teacherMapper.selectCount(new QueryWrapper<Teacher>().eq("department_id", id)) > 0
                || courseMapper.selectCount(new QueryWrapper<Course>().eq("department_id", id)) > 0;
        if (referenced) {
            throw new BizException("存在关联数据，无法删除");
        }
        departmentMapper.deleteById(id);
    }

    private Department getOrThrow(Long id) {
        Department entity = departmentMapper.selectById(id);
        if (entity == null) {
            throw new BizException("院系不存在");
        }
        return entity;
    }

    private void checkCodeUnique(String code, Long excludeId) {
        QueryWrapper<Department> wrapper = new QueryWrapper<Department>().eq("code", code);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        if (departmentMapper.selectCount(wrapper) > 0) {
            throw new BizException("编码已存在");
        }
    }
}
