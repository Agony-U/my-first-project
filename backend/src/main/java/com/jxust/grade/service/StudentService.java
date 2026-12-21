package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.BizException;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.StudentForm;
import com.jxust.grade.entity.ClassInfo;
import com.jxust.grade.entity.Student;
import com.jxust.grade.entity.SysUser;
import com.jxust.grade.mapper.ClassInfoMapper;
import com.jxust.grade.mapper.StudentMapper;
import com.jxust.grade.mapper.SysUserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 学生管理：创建时同步建 sys_user（username=学号，默认密码 123456）；改学号同步登录名；无业务记录时级联删账号。 */
@Service
public class StudentService {

    private static final String DEFAULT_PASSWORD = "123456";

    private final StudentMapper studentMapper;
    private final SysUserMapper sysUserMapper;
    private final ClassInfoMapper classInfoMapper;
    private final PasswordEncoder passwordEncoder;

    public StudentService(StudentMapper studentMapper, SysUserMapper sysUserMapper,
                          ClassInfoMapper classInfoMapper, PasswordEncoder passwordEncoder) {
        this.studentMapper = studentMapper;
        this.sysUserMapper = sysUserMapper;
        this.classInfoMapper = classInfoMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public PageResult<Student> page(int page, int size, String keyword) {
        QueryWrapper<Student> wrapper = new QueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like("student_no", keyword).or().like("name", keyword));
        }
        wrapper.orderByAsc("id");
        Page<Student> result = studentMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), page, size);
    }

    @Transactional
    public Student create(StudentForm form) {
        checkClass(form.classId());
        checkStudentNoUnique(form.studentNo(), null);
        checkUsernameUnique(form.studentNo(), null);
        SysUser user = new SysUser();
        user.setUsername(form.studentNo());
        user.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
        user.setRole("STUDENT");
        user.setRealName(form.name());
        user.setStatus(1);
        try {
            sysUserMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        Student entity = new Student();
        entity.setUserId(user.getId());
        apply(entity, form);
        if (entity.getStatus() == null) {
            entity.setStatus("在读");
        }
        try {
            studentMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        return entity;
    }

    @Transactional
    public Student update(Long id, StudentForm form) {
        Student entity = getOrThrow(id);
        checkClass(form.classId());
        if (!form.studentNo().equals(entity.getStudentNo())) {
            checkStudentNoUnique(form.studentNo(), id);
            checkUsernameUnique(form.studentNo(), entity.getUserId());
        }
        apply(entity, form);
        try {
            studentMapper.updateById(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException("编码已存在");
        }
        syncUser(entity.getUserId(), form.studentNo(), form.name());
        return entity;
    }

    @Transactional
    public void delete(Long id) {
        Student entity = getOrThrow(id);
        if (studentMapper.countEnrollments(id) > 0 || studentMapper.countAppeals(id) > 0) {
            throw new BizException("存在关联数据，无法删除");
        }
        studentMapper.deleteById(id);
        sysUserMapper.deleteById(entity.getUserId());
    }

    private void apply(Student entity, StudentForm form) {
        entity.setStudentNo(form.studentNo());
        entity.setName(form.name());
        entity.setGender(form.gender());
        entity.setClassId(form.classId());
        entity.setEnrollmentYear(form.enrollmentYear());
        if (form.status() != null) {
            entity.setStatus(form.status());
        }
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

    private Student getOrThrow(Long id) {
        Student entity = studentMapper.selectById(id);
        if (entity == null) {
            throw new BizException("学生不存在");
        }
        return entity;
    }

    private void checkClass(Long classId) {
        ClassInfo clazz = classInfoMapper.selectById(classId);
        if (clazz == null) {
            throw new BizException("所属班级不存在");
        }
    }

    private void checkStudentNoUnique(String studentNo, Long excludeId) {
        QueryWrapper<Student> wrapper = new QueryWrapper<Student>().eq("student_no", studentNo);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        if (studentMapper.selectCount(wrapper) > 0) {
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
