package com.jxust.grade.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 标记需要写入 sys_operation_log 的关键操作（由 LogAspect 环绕记录）。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Log {

    /** 业务模块，如「成绩管理」。 */
    String module();

    /** 操作动作，如「审核成绩」。 */
    String action();
}
