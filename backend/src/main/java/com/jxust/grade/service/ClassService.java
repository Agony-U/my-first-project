package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.ClassForm;
import com.jxust.grade.entity.ClassInfo;
import com.jxust.grade.entity.Major;
import com.jxust.grade.entity.Student;
import com.jxust.grade.mapper.ClassInfoMapper;
import com.jxust.grade.mapper.MajorMapper;
import com.jxust.grade.mapper.StudentMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 班级管理：所属专业必须存在；删除前校验学生引用。 */
@Service
public class ClassService {

    private final ClassInfoMapper classInfoMapper;
    private final MajorMapper majorMapper;
    private final StudentMapper studentMapper;

    public ClassService(ClassInfoMapper classInfoMapper, MajorMapper majorMapper, StudentMapper studentMapper) {
        this.classInfoMapper = classInfoMapper;
        this.majorMapper = majorMapper;
        this.studentMapper = studentMapper;
    }

    public PageResult<ClassInfo> page(int page, int size, String keyword) {
        QueryWrapper<ClassInfo> wrapper = new QueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.like("name", keyword);
        }
        wrapper.orderByAsc("id");
        Page<ClassInfo> result = classInfoMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), page, size);
    }

    public ClassInfo create(ClassForm form) {
        checkMajor(form.majorId());
        ClassInfo entity = new ClassInfo();
        apply(entity, form);
        classInfoMapper.insert(entity);
        return entity;
    }

    public ClassInfo update(Long id, ClassForm form) {
        ClassInfo entity = getOrThrow(id);
        checkMajor(form.majorId());
        apply(entity, form);
        classInfoMapper.updateById(entity);
        return entity;
    }

    public void delete(Long id) {
        getOrThrow(id);
        if (studentMapper.selectCount(new QueryWrapper<Student>().eq("class_id", id)) > 0) {
            throw new BizException("存在关联数据，无法删除");
        }
        classInfoMapper.deleteById(id);
    }

    private void apply(ClassInfo entity, ClassForm form) {
        entity.setMajorId(form.majorId());
        entity.setName(form.name());
        entity.setGrade(form.grade());
    }

    private ClassInfo getOrThrow(Long id) {
        ClassInfo entity = classInfoMapper.selectById(id);
        if (entity == null) {
            throw new BizException("班级不存在");
        }
        return entity;
    }

    private void checkMajor(Long majorId) {
        Major major = majorMapper.selectById(majorId);
        if (major == null) {
            throw new BizException("所属专业不存在");
        }
    }
}
