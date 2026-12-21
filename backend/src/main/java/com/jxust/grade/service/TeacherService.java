package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.TeacherForm;
import com.jxust.grade.entity.Department;
import com.jxust.grade.entity.SysUser;
import com.jxust.grade.entity.Teacher;
import com.jxust.grade.mapper.DepartmentMapper;
import com.jxust.grade.mapper.SysUserMapper;
import com.jxust.grade.mapper.TeacherMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 教师管理：创建时同步建 sys_user（username=工号，默认密码 123456）；改工号同步登录名；无教学班时级联删账号。 */
@Service
public class TeacherService {

    private static final String DEFAULT_PASSWORD = "123456";

    private final TeacherMapper teacherMapper;
    private final SysUserMapper sysUserMapper;
    private final DepartmentMapper departmentMapper;
    private final PasswordEncoder passwordEncoder;

    public TeacherService(TeacherMapper teacherMapper, SysUserMapper sysUserMapper,
                          DepartmentMapper departmentMapper, PasswordEncoder passwordEncoder) {
        this.teacherMapper = teacherMapper;
        this.sysUserMapper = sysUserMapper;
        this.departmentMapper = departmentMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public PageResult<Teacher> page(int page, int size, String keyword) {
        QueryWrapper<Teacher> wrapper = new QueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like("teacher_no", keyword).or().like("name", keyword));
        }
        wrapper.orderByAsc("id");
        Page<Teacher> result = teacherMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), page, size);
    }

    @Transactional
    public Teacher create(TeacherForm form) {
        checkDepartment(form.departmentId());
        checkTeacherNoUnique(form.teacherNo(), null);
        checkUsernameUnique(form.teacherNo(), null);
        SysUser user = new SysUser();
        user.setUsername(form.teacherNo());
        user.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
        user.setRole("TEACHER");
        user.setRealName(form.name());
        user.setStatus(1);
        try {
            sysUserMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        Teacher entity = new Teacher();
        entity.setUserId(user.getId());
        apply(entity, form);
        try {
            teacherMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    @Transactional
    public Teacher update(Long id, TeacherForm form) {
        Teacher entity = getOrThrow(id);
        checkDepartment(form.departmentId());
        if (!form.teacherNo().equals(entity.getTeacherNo())) {
            checkTeacherNoUnique(form.teacherNo(), id);
            checkUsernameUnique(form.teacherNo(), entity.getUserId());
        }
        apply(entity, form);
        try {
            teacherMapper.updateById(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        syncUser(entity.getUserId(), form.teacherNo(), form.name());
        return entity;
    }

    @Transactional
    public void delete(Long id) {
        Teacher entity = getOrThrow(id);
        if (teacherMapper.countTeachingClasses(id) > 0) {
            throw new BizException("存在关联数据，无法删除");
        }
        teacherMapper.deleteById(id);
        sysUserMapper.deleteById(entity.getUserId());
    }

    private void apply(Teacher entity, TeacherForm form) {
        entity.setTeacherNo(form.teacherNo());
        entity.setName(form.name());
        entity.setGender(form.gender());
        entity.setTitle(form.title());
        entity.setDepartmentId(form.departmentId());
    }

    private void syncUser(Long userId, String username, String realName) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            return;
        }
        user.setUsername(username);
        user.setRealName(realName);
        try {
            sysUserMapper.updateById(user);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
    }

    private Teacher getOrThrow(Long id) {
        Teacher entity = teacherMapper.selectById(id);
        if (entity == null) {
            throw new BizException("教师不存在");
        }
        return entity;
    }

    private void checkDepartment(Long departmentId) {
        Department department = departmentMapper.selectById(departmentId);
        if (department == null) {
            throw new BizException("所属院系不存在");
        }
    }

    private void checkTeacherNoUnique(String teacherNo, Long excludeId) {
        QueryWrapper<Teacher> wrapper = new QueryWrapper<Teacher>().eq("teacher_no", teacherNo);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        if (teacherMapper.selectCount(wrapper) > 0) {
            throw new BizException("编码已存在");
        }
    }

    private void checkUsernameUnique(String username, Long excludeUserId) {
        QueryWrapper<SysUser> wrapper = new QueryWrapper<SysUser>().eq("username", username);
        if (excludeUserId != null) {
            wrapper.ne("id", excludeUserId);
        }
        if (sysUserMapper.selectCount(wrapper) > 0) {
            throw new BizException("编码已存在");
        }
    }
}
