package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.CourseForm;
import com.jxust.grade.entity.Course;
import com.jxust.grade.entity.Department;
import com.jxust.grade.mapper.CourseMapper;
import com.jxust.grade.mapper.DepartmentMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.Set;

/** 课程管理：权重和=100 且各项 0..100；学分>0；类别取 schema.sql 枚举；编码唯一；删除前校验教学班引用。 */
@Service
public class CourseService {

    private static final Set<String> CATEGORIES =
            Set.of("PUBLIC_REQUIRED", "MAJOR_REQUIRED", "MAJOR_ELECTIVE", "PUBLIC_ELECTIVE");

    private final CourseMapper courseMapper;
    private final DepartmentMapper departmentMapper;

    public CourseService(CourseMapper courseMapper, DepartmentMapper departmentMapper) {
        this.courseMapper = courseMapper;
        this.departmentMapper = departmentMapper;
    }

    public PageResult<Course> page(int page, int size, String keyword) {
        QueryWrapper<Course> wrapper = new QueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like("code", keyword).or().like("name", keyword));
        }
        wrapper.orderByAsc("id");
        Page<Course> result = courseMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), page, size);
    }

    public Course create(CourseForm form) {
        validate(form);
        checkDepartment(form.departmentId());
        checkCodeUnique(form.code(), null);
        Course entity = new Course();
        apply(entity, form);
        try {
            courseMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    public Course update(Long id, CourseForm form) {
        Course entity = getOrThrow(id);
        validate(form);
        checkDepartment(form.departmentId());
        checkCodeUnique(form.code(), id);
        apply(entity, form);
        try {
            courseMapper.updateById(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    public void delete(Long id) {
        getOrThrow(id);
        if (courseMapper.countTeachingClasses(id) > 0) {
            throw new BizException("存在关联数据，无法删除");
        }
        courseMapper.deleteById(id);
    }

    private void validate(CourseForm form) {
        if (form.credit() == null || form.credit().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException("学分必须大于0");
        }
        if (form.category() == null || !CATEGORIES.contains(form.category())) {
            throw new BizException("课程类别不合法");
        }
        Integer usual = form.usualWeight();
        Integer experiment = form.experimentWeight();
        Integer last = form.finalWeight();
        if (usual == null || experiment == null || last == null) {
            throw new BizException("成绩权重不能为空");
        }
        if (usual < 0 || usual > 100 || experiment < 0 || experiment > 100 || last < 0 || last > 100) {
            throw new BizException("成绩权重必须在0到100之间");
        }
        if (usual + experiment + last != 100) {
            throw new BizException("成绩权重之和必须为100");
        }
    }

    private void apply(Course entity, CourseForm form) {
        entity.setCode(form.code());
        entity.setName(form.name());
        entity.setCredit(form.credit());
        entity.setHours(form.hours());
        entity.setCategory(form.category());
        entity.setDepartmentId(form.departmentId());
        entity.setUsualWeight(form.usualWeight());
        entity.setExperimentWeight(form.experimentWeight());
        entity.setFinalWeight(form.finalWeight());
    }

    private Course getOrThrow(Long id) {
        Course entity = courseMapper.selectById(id);
        if (entity == null) {
            throw new BizException("课程不存在");
        }
        return entity;
    }

    private void checkDepartment(Long departmentId) {
        Department department = departmentMapper.selectById(departmentId);
        if (department == null) {
            throw new BizException("所属院系不存在");
        }
    }

    private void checkCodeUnique(String code, Long excludeId) {
        QueryWrapper<Course> wrapper = new QueryWrapper<Course>().eq("code", code);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        if (courseMapper.selectCount(wrapper) > 0) {
            throw new BizException("编码已存在");
        }
    }
}
