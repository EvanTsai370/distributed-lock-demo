package com.demo.lock.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * SpEL 表达式 key 生成器
 */
@Slf4j
@Component
public class SpelKeyGenerator {

    private final ExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();

    /**
     * 根据 SpEL 表达式生成 key
     */
    public String generateKey(String spel, Method method, Object[] args) {
        String[] parameterNames = nameDiscoverer.getParameterNames(method);
        if (parameterNames == null || parameterNames.length == 0) {
            log.warn("方法参数名无法解析: {}", method.getName());
            return spel;
        }

        EvaluationContext context = new StandardEvaluationContext();

        // 设置参数变量
        for (int i = 0; i < parameterNames.length; i++) {
            context.setVariable(parameterNames[i], args[i]);
            // 同时支持 #p0, #p1 这种方式
            context.setVariable("p" + i, args[i]);
        }

        try {
            Expression expression = parser.parseExpression(spel);
            Object value = expression.getValue(context);
            return value != null ? value.toString() : "";
        } catch (Exception e) {
            log.error("SpEL 解析失败: {}", spel, e);
            throw new IllegalArgumentException("Invalid SpEL expression: " + spel, e);
        }
    }

    /**
     * 从对象中提取字段值
     */
    public String extractFieldValue(Object obj, String fieldName) {
        if (obj == null) {
            return "";
        }

        try {
            Field field = obj.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            Object value = field.get(obj);
            return value != null ? value.toString() : "";
        } catch (Exception e) {
            log.error("字段值提取失败: {} from {}", fieldName, obj.getClass(), e);
            return "";
        }
    }
}
