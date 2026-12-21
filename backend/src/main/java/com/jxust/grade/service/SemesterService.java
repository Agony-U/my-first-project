package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.SemesterForm;
import com.jxust.grade.entity.Semester;
import com.jxust.grade.mapper.SemesterMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 学期管理：名称唯一；is_current 全表唯一（设当前先清旧当前）；选课开始<=结束；删除前校验教学班引用。 */
@Service
public class SemesterService {

    private final SemesterMapper semesterMapper;

    public SemesterService(SemesterMapper semesterMapper) {
        this.semesterMapper = semesterMapper;
    }

    public PageResult<Semester> page(int page, int size, String keyword) {
        QueryWrapper<Semester> wrapper = new QueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.like("name", keyword);
        }
        wrapper.orderByAsc("id");
        Page<Semester> result = semesterMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), page, size);
    }

    @Transactional
    public Semester create(SemesterForm form) {
        checkSelectionWindow(form);
        checkNameUnique(form.name(), null);
        int isCurrent = form.isCurrent() == null ? 0 : form.isCurrent();
        if (isCurrent == 1) {
            clearCurrent(null);
        }
        Semester entity = new Semester();
        apply(entity, form);
        entity.setIsCurrent(isCurrent);
        try {
            semesterMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    @Transactional
    public Semester update(Long id, SemesterForm form) {
        Semester entity = getOrThrow(id);
        checkSelectionWindow(form);
        checkNameUnique(form.name(), id);
        apply(entity, form);
        if (form.isCurrent() != null) {
            if (form.isCurrent() == 1) {
                clearCurrent(id);
            }
            entity.setIsCurrent(form.isCurrent());
        }
        try {
            semesterMapper.updateById(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    public void delete(Long id) {
        getOrThrow(id);
        if (semesterMapper.countTeachingClasses(id) > 0) {
            throw new BizException("存在关联数据，无法删除");
        }
        semesterMapper.deleteById(id);
    }

    /** 清除其他学期的当前标记；excludeId 为本次设为当前的学期自身。 */
    private void clearCurrent(Long excludeId) {
        Semester clear = new Semester();
        clear.setIsCurrent(0);
        QueryWrapper<Semester> wrapper = new QueryWrapper<Semester>().eq("is_current", 1);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        semesterMapper.update(clear, wrapper);
    }

    private void apply(Semester entity, SemesterForm form) {
        entity.setName(form.name());
        entity.setStartDate(form.startDate());
        entity.setEndDate(form.endDate());
        entity.setSelectionStart(form.selectionStart());
        entity.setSelectionEnd(form.selectionEnd());
    }

    private void checkSelectionWindow(SemesterForm form) {
        if (form.selectionStart() != null && form.selectionEnd() != null
                && form.selectionStart().isAfter(form.selectionEnd())) {
            throw new BizException("选课开始时间不能晚于选课结束时间");
        }
    }

    private Semester getOrThrow(Long id) {
        Semester entity = semesterMapper.selectById(id);
        if (entity == null) {
            throw new BizException("学期不存在");
        }
        return entity;
    }

    private void checkNameUnique(String name, Long excludeId) {
        QueryWrapper<Semester> wrapper = new QueryWrapper<Semester>().eq("name", name);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        if (semesterMapper.selectCount(wrapper) > 0) {
            throw new BizException("编码已存在");
        }
    }
}
