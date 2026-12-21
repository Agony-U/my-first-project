package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.MajorForm;
import com.jxust.grade.entity.ClassInfo;
import com.jxust.grade.entity.Department;
import com.jxust.grade.entity.Major;
import com.jxust.grade.mapper.ClassInfoMapper;
import com.jxust.grade.mapper.DepartmentMapper;
import com.jxust.grade.mapper.MajorMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 专业管理：编码唯一；所属院系必须存在；删除前校验班级引用。 */
@Service
public class MajorService {

    private final MajorMapper majorMapper;
    private final DepartmentMapper departmentMapper;
    private final ClassInfoMapper classInfoMapper;

    public MajorService(MajorMapper majorMapper, DepartmentMapper departmentMapper, ClassInfoMapper classInfoMapper) {
        this.majorMapper = majorMapper;
        this.departmentMapper = departmentMapper;
        this.classInfoMapper = classInfoMapper;
    }

    public PageResult<Major> page(int page, int size, String keyword) {
        QueryWrapper<Major> wrapper = new QueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like("code", keyword).or().like("name", keyword));
        }
        wrapper.orderByAsc("id");
        Page<Major> result = majorMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), page, size);
    }

    public Major create(MajorForm form) {
        checkDepartment(form.departmentId());
        checkCodeUnique(form.code(), null);
        Major entity = new Major();
        apply(entity, form);
        try {
            majorMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    public Major update(Long id, MajorForm form) {
        Major entity = getOrThrow(id);
        checkDepartment(form.departmentId());
        checkCodeUnique(form.code(), id);
        apply(entity, form);
        try {
            majorMapper.updateById(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    public void delete(Long id) {
        getOrThrow(id);
        if (classInfoMapper.selectCount(new QueryWrapper<ClassInfo>().eq("major_id", id)) > 0) {
            throw new BizException("存在关联数据，无法删除");
        }
        majorMapper.deleteById(id);
    }

    private void apply(Major entity, MajorForm form) {
        entity.setDepartmentId(form.departmentId());
        entity.setCode(form.code());
        entity.setName(form.name());
        entity.setDuration(form.duration());
    }

    private Major getOrThrow(Long id) {
        Major entity = majorMapper.selectById(id);
        if (entity == null) {
            throw new BizException("专业不存在");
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
        QueryWrapper<Major> wrapper = new QueryWrapper<Major>().eq("code", code);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        if (majorMapper.selectCount(wrapper) > 0) {
            throw new BizException("编码已存在");
        }
    }
}
