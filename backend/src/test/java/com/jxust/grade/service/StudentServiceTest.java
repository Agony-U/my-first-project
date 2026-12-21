package com.jxust.grade.service;

import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.StudentForm;
import com.jxust.grade.entity.ClassInfo;
import com.jxust.grade.entity.Student;
import com.jxust.grade.entity.SysUser;
import com.jxust.grade.mapper.ClassInfoMapper;
import com.jxust.grade.mapper.StudentMapper;
import com.jxust.grade.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** StudentService 纯单元测试：创建学生须同时建 sys_user（学号登录名 + BCrypt(123456)）。 */
class StudentServiceTest {

    private StudentMapper studentMapper;
    private SysUserMapper userMapper;
    private ClassInfoMapper classInfoMapper;
    private PasswordEncoder encoder;
    private StudentService studentService;

    @BeforeEach
    void setUp() {
        studentMapper = mock(StudentMapper.class);
        userMapper = mock(SysUserMapper.class);
        classInfoMapper = mock(ClassInfoMapper.class);
        encoder = new BCryptPasswordEncoder();
        when(studentMapper.selectCount(any())).thenReturn(0L);
        when(userMapper.selectCount(any())).thenReturn(0L);
        ClassInfo clazz = new ClassInfo();
        clazz.setId(1L);
        when(classInfoMapper.selectById(any())).thenReturn(clazz);
        when(userMapper.insert(any(SysUser.class))).thenAnswer(inv -> {
            inv.getArgument(0, SysUser.class).setId(99L);
            return 1;
        });
        when(studentMapper.insert(any(Student.class))).thenAnswer(inv -> {
            inv.getArgument(0, Student.class).setId(5L);
            return 1;
        });
        studentService = new StudentService(studentMapper, userMapper, classInfoMapper, encoder);
    }

    private StudentForm form(String studentNo) {
        return new StudentForm(studentNo, "张三", "男", 1L, 2023, null);
    }

    private Student existingStudent() {
        Student s = new Student();
        s.setId(5L);
        s.setUserId(99L);
        s.setStudentNo("2023010101");
        s.setName("张三");
        s.setClassId(1L);
        s.setEnrollmentYear(2023);
        s.setStatus("在读");
        return s;
    }

    @Test
    void createInsertsSysUserWithStudentNoUsernameAndBCrypt123456() {
        Student created = studentService.create(form("2023010199"));

        ArgumentCaptor<SysUser> userCaptor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).insert(userCaptor.capture());
        SysUser user = userCaptor.getValue();
        assertThat(user.getUsername()).isEqualTo("2023010199");
        assertThat(user.getRole()).isEqualTo("STUDENT");
        assertThat(user.getRealName()).isEqualTo("张三");
        assertThat(user.getStatus()).isEqualTo(1);
        assertThat(encoder.matches("123456", user.getPassword())).isTrue();

        ArgumentCaptor<Student> studentCaptor = ArgumentCaptor.forClass(Student.class);
        verify(studentMapper).insert(studentCaptor.capture());
        assertThat(studentCaptor.getValue().getUserId()).isEqualTo(99L);
        assertThat(studentCaptor.getValue().getStudentNo()).isEqualTo("2023010199");
        assertThat(studentCaptor.getValue().getStatus()).isEqualTo("在读");
        assertThat(created.getId()).isEqualTo(5L);

        InOrder order = inOrder(userMapper, studentMapper);
        order.verify(userMapper).insert(any(SysUser.class));
        order.verify(studentMapper).insert(any(Student.class));
    }

    @Test
    void createWithDuplicateStudentNoThrows() {
        when(studentMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> studentService.create(form("2023010199")))
                .isInstanceOf(BizException.class)
                .hasMessage("编码已存在");
        verify(userMapper, never()).insert(any(SysUser.class));
        verify(studentMapper, never()).insert(any(Student.class));
    }

    @Test
    void createWithTakenUsernameThrows() {
        when(userMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> studentService.create(form("2023010199")))
                .isInstanceOf(BizException.class)
                .hasMessage("编码已存在");
        verify(userMapper, never()).insert(any(SysUser.class));
        verify(studentMapper, never()).insert(any(Student.class));
    }

    @Test
    void updateStudentNoSyncsSysUserUsername() {
        when(studentMapper.selectById(5L)).thenReturn(existingStudent());
        SysUser user = new SysUser();
        user.setId(99L);
        user.setUsername("2023010101");
        user.setRole("STUDENT");
        when(userMapper.selectById(99L)).thenReturn(user);

        studentService.update(5L, form("2023010102"));

        ArgumentCaptor<SysUser> userCaptor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(userCaptor.capture());
        assertThat(userCaptor.getValue().getUsername()).isEqualTo("2023010102");
        ArgumentCaptor<Student> studentCaptor = ArgumentCaptor.forClass(Student.class);
        verify(studentMapper).updateById(studentCaptor.capture());
        assertThat(studentCaptor.getValue().getStudentNo()).isEqualTo("2023010102");
    }

    @Test
    void deleteWithoutBusinessRecordsCascadeDeletesSysUser() {
        when(studentMapper.selectById(5L)).thenReturn(existingStudent());
        when(studentMapper.countEnrollments(5L)).thenReturn(0L);
        when(studentMapper.countAppeals(5L)).thenReturn(0L);

        studentService.delete(5L);

        verify(studentMapper).deleteById(5L);
        verify(userMapper).deleteById(99L);
    }

    @Test
    void deleteWithEnrollmentThrows() {
        when(studentMapper.selectById(5L)).thenReturn(existingStudent());
        when(studentMapper.countEnrollments(5L)).thenReturn(1L);
        assertThatThrownBy(() -> studentService.delete(5L))
                .isInstanceOf(BizException.class)
                .hasMessage("存在关联数据，无法删除");
        verify(studentMapper, never()).deleteById(5L);
        verify(userMapper, never()).deleteById(99L);
    }
}
