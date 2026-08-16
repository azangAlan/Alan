package com.qcby.agent.tool;

import java.lang.reflect.Method;

public class ToolMethod {
    private final Object bean;
    private final Method method;

    public ToolMethod(Object bean, Method method) {
        this.bean = bean;
        this.method = method;
    }

    public Object invoke(Object... args) throws Exception {
        return method.invoke(bean, args);
    }

    public Method getMethod() {
        return method;
    }
}
