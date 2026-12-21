package com.jxust.grade.common;

import com.jxust.grade.entity.SysOperationLog;
import com.jxust.grade.mapper.SysOperationLogMapper;
import com.jxust.grade.security.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Arrays;

/** 关键操作留痕：业务成功后写 sys_operation_log（模块/动作/操作人/IP）；日志失败不影响业务。 */
@Aspect
@Component
public class LogAspect {

    private static final Logger LOGGER = LoggerFactory.getLogger(LogAspect.class);
    private static final int DETAIL_MAX = 500;

    private final SysOperationLogMapper logMapper;

    public LogAspect(SysOperationLogMapper logMapper) {
        this.logMapper = logMapper;
    }

    @Around("@annotation(log)")
    public Object around(ProceedingJoinPoint pjp, Log log) throws Throwable {
        Object result = pjp.proceed();
        try {
            record(pjp, log);
        } catch (Exception e) {
            LOGGER.warn("操作日志记录失败：{}", e.getMessage());
        }
        return result;
    }

    private void record(ProceedingJoinPoint pjp, Log log) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser user)) {
            return; // 无登录身份不记（operator_id NOT NULL）
        }
        SysOperationLog entry = new SysOperationLog();
        entry.setOperatorId(user.id());
        entry.setModule(log.module());
        entry.setAction(log.action());
        entry.setDetail(detail(pjp));
        entry.setIp(clientIp());
        entry.setCreatedAt(LocalDateTime.now());
        logMapper.insert(entry);
    }

    private String detail(ProceedingJoinPoint pjp) {
        String text = pjp.getSignature().toShortString() + " " + Arrays.toString(pjp.getArgs());
        return text.length() <= DETAIL_MAX ? text : text.substring(0, DETAIL_MAX);
    }

    private String clientIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return null;
        }
        HttpServletRequest request = attrs.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
