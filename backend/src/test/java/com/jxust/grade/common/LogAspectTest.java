package com.jxust.grade.common;

import com.jxust.grade.entity.SysOperationLog;
import com.jxust.grade.mapper.SysOperationLogMapper;
import com.jxust.grade.security.LoginUser;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** LogAspect 纯单元测试：模块/动作/操作人/IP 留痕，日志失败不破坏业务。 */
class LogAspectTest {

    private SysOperationLogMapper logMapper;
    private LogAspect aspect;
    private ProceedingJoinPoint pjp;
    private Log log;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() throws Throwable {
        logMapper = mock(SysOperationLogMapper.class);
        aspect = new LogAspect(logMapper);
        pjp = mock(ProceedingJoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.toShortString()).thenReturn("GradeController.review(..)");
        when(pjp.getSignature()).thenReturn(signature);
        when(pjp.getArgs()).thenReturn(new Object[]{1L, 100L, true});
        when(pjp.proceed()).thenReturn("OK");
        log = mock(Log.class);
        when(log.module()).thenReturn("成绩管理");
        when(log.action()).thenReturn("审核成绩");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new LoginUser(1L, "admin", "ADMIN"), null));
        request = new MockHttpServletRequest();
        request.setRemoteAddr("10.1.2.3");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void recordsModuleActionOperatorIp() throws Throwable {
        Object result = aspect.around(pjp, log);
        assertThat(result).isEqualTo("OK");
        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(logMapper).insert(captor.capture());
        SysOperationLog entry = captor.getValue();
        assertThat(entry.getModule()).isEqualTo("成绩管理");
        assertThat(entry.getAction()).isEqualTo("审核成绩");
        assertThat(entry.getOperatorId()).isEqualTo(1L);
        assertThat(entry.getIp()).isEqualTo("10.1.2.3");
        assertThat(entry.getDetail()).contains("GradeController.review");
        assertThat(entry.getCreatedAt()).isNotNull();
    }

    @Test
    void logFailureDoesNotBreakBusiness() throws Throwable {
        doThrow(new RuntimeException("db down")).when(logMapper).insert(any(SysOperationLog.class));
        assertThat(aspect.around(pjp, log)).isEqualTo("OK");
    }

    @Test
    void anonymousSkipsLog() throws Throwable {
        SecurityContextHolder.clearContext();
        assertThat(aspect.around(pjp, log)).isEqualTo("OK");
        verify(logMapper, never()).insert(any(SysOperationLog.class));
    }

    @Test
    void businessFailurePropagatesWithoutLog() throws Throwable {
        when(pjp.proceed()).thenThrow(new IllegalStateException("业务失败"));
        assertThatThrownBy(() -> aspect.around(pjp, log))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("业务失败");
        verify(logMapper, never()).insert(any(SysOperationLog.class));
    }

    @Test
    void xForwardedForPreferred() throws Throwable {
        request.addHeader("X-Forwarded-For", "203.0.113.9, 10.0.0.1");
        aspect.around(pjp, log);
        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(logMapper).insert(captor.capture());
        assertThat(captor.getValue().getIp()).isEqualTo("203.0.113.9");
    }

    @Test
    void detailTruncatedTo500() throws Throwable {
        when(pjp.getArgs()).thenReturn(new Object[]{"x".repeat(2000)});
        aspect.around(pjp, log);
        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(logMapper).insert(captor.capture());
        assertThat(captor.getValue().getDetail()).isNotNull();
        assertThat(captor.getValue().getDetail().length()).isLessThanOrEqualTo(500);
    }
}
