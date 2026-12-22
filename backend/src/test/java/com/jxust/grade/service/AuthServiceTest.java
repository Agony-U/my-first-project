package com.jxust.grade.service;

import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.LoginResponse;
import com.jxust.grade.entity.SysUser;
import com.jxust.grade.mapper.SysUserMapper;
import com.jxust.grade.security.JwtUtil;
import com.jxust.grade.security.LoginUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private static final String SECRET = "unit-test-secret-key-0123456789-0123456789-0123456789";

    private SysUserMapper userMapper;
    private JwtUtil jwtUtil;
    private PasswordEncoder encoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userMapper = mock(SysUserMapper.class);
        jwtUtil = new JwtUtil(SECRET, 24);
        encoder = new BCryptPasswordEncoder();
        authService = new AuthService(userMapper, jwtUtil, encoder);
    }

    private SysUser user(String username, String rawPassword, String role, int status) {
        SysUser u = new SysUser();
        u.setId(7L);
        u.setUsername(username);
        u.setPassword(encoder.encode(rawPassword));
        u.setRole(role);
        u.setRealName("测试用户");
        u.setStatus(status);
        return u;
    }

    @Test
    void loginWithWrongPasswordThrows() {
        when(userMapper.selectOne(any())).thenReturn(user("admin", "right-password", "ADMIN", 1));
        assertThatThrownBy(() -> authService.login("admin", "wrong"))
                .isInstanceOf(BizException.class)
                .hasMessage("用户名或密码错误");
    }

    @Test
    void loginWithUnknownUserThrowsSameMessage() {
        when(userMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> authService.login("nobody", "123456"))
                .isInstanceOf(BizException.class)
                .hasMessage("用户名或密码错误");
    }

    @Test
    void loginWithDisabledAccountThrows() {
        when(userMapper.selectOne(any())).thenReturn(user("admin", "123456", "ADMIN", 0));
        assertThatThrownBy(() -> authService.login("admin", "123456"))
                .isInstanceOf(BizException.class)
                .hasMessage("账号已被禁用");
    }

    @Test
    void loginSuccessReturnsTokenAndUserInfo() {
        when(userMapper.selectOne(any())).thenReturn(user("T001", "123456", "TEACHER", 1));
        LoginResponse resp = authService.login("T001", "123456");
        assertThat(resp.token()).isNotBlank();
        LoginUser parsed = jwtUtil.parse(resp.token());
        assertThat(parsed.id()).isEqualTo(7L);
        assertThat(parsed.username()).isEqualTo("T001");
        assertThat(parsed.role()).isEqualTo("TEACHER");
        assertThat(resp.user().id()).isEqualTo(7L);
        assertThat(resp.user().username()).isEqualTo("T001");
        assertThat(resp.user().realName()).isEqualTo("测试用户");
        assertThat(resp.user().role()).isEqualTo("TEACHER");
    }

    @Test
    void changePasswordWithWrongOldThrows() {
        when(userMapper.selectById(7L)).thenReturn(user("admin", "old-pass", "ADMIN", 1));
        assertThatThrownBy(() -> authService.changePassword(7L, "bad-old", "new-pass"))
                .isInstanceOf(BizException.class)
                .hasMessage("原密码错误");
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void changePasswordSuccessStoresNewBCryptHash() {
        when(userMapper.selectById(7L)).thenReturn(user("admin", "old-pass", "ADMIN", 1));
        authService.changePassword(7L, "old-pass", "new-pass-123");
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(encoder.matches("new-pass-123", captor.getValue().getPassword())).isTrue();
    }

    @Test
    void resetPasswordUnknownUserThrows() {
        when(userMapper.selectById(404L)).thenReturn(null);
        assertThatThrownBy(() -> authService.resetPassword(404L))
                .isInstanceOf(BizException.class)
                .hasMessage("用户不存在");
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void resetPasswordStoresDefaultPasswordAsBcrypt() {
        SysUser user = user("2023010101", "forgotten-pass", "STUDENT", 1);
        when(userMapper.selectById(7L)).thenReturn(user);
        authService.resetPassword(7L);
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(encoder.matches("123456", captor.getValue().getPassword())).isTrue();
        assertThat(encoder.matches("forgotten-pass", captor.getValue().getPassword())).isFalse();
    }
}
