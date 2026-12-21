package com.jxust.grade.dto;

/**
 * 登录返回的用户信息（不含密码）。
 */
public record UserInfo(Long id, String username, String realName, String role) {
}