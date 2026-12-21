package com.jxust.grade.common;

/** 统一返回体：code=0 成功 / 401 未认证 / 403 无权限 / 400 业务错误 / 500 服务器错误。 */
public record Result<T>(int code, String message, T data) {

    public static Result<Void> ok() {
        return new Result<>(0, "成功", null);
    }

    public static <T> Result<T> ok(T data) {
        return new Result<>(0, "成功", data);
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }
}
