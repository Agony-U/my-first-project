package com.jxust.grade.security;

/**
 * 认证通过后的用户主体，存放于 SecurityContext。
 */
public record LoginUser(Long id, String username, String role) {
}