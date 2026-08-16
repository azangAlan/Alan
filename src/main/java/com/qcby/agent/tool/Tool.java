package com.qcby.agent.tool;

import com.qcby.agent.enums.ToolCategory;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Tool {
    String name();
    String description();
    ToolCategory category();
    String[] requiredRoles() default {};
    int timeout() default 30;
}
