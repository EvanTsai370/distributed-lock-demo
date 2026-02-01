package com.demo.lock.aspect;

import com.demo.lock.annotation.DistributedLock;
import com.demo.lock.annotation.LockKey;
import com.demo.lock.core.LockResult;
import com.demo.lock.core.LockService;
import com.demo.lock.enums.FailStrategy;
import com.demo.lock.exception.LockException;
import com.demo.lock.exception.LockTimeoutException;
import com.demo.lock.handler.LockFailureHandler;
import com.demo.lock.util.SpelKeyGenerator;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;

/**
 * 分布式锁 AOP 切面
 */
@Slf4j
@Aspect
@Component
public class DistributedLockAspect {

    @Resource
    private LockService lockService;

    @Resource
    private SpelKeyGenerator spelKeyGenerator;

    @Autowired(required = false)
    private LockFailureHandler lockFailureHandler;

    @Around("@annotation(com.demo.lock.annotation.DistributedLock)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        DistributedLock lockAnnotation = method.getAnnotation(DistributedLock.class);

        // 生成锁 key
        String lockKey = generateLockKey(joinPoint, lockAnnotation, method);

        log.debug("尝试获取锁: {}", lockKey);

        // 尝试获取锁
        LockResult lockResult = lockService.tryLock(
                lockKey,
                lockAnnotation.type(),
                lockAnnotation.waitTime(),
                lockAnnotation.leaseTime(),
                lockAnnotation.timeUnit()
        );

        if (!lockResult.isSuccess()) {
            return handleLockFailure(lockAnnotation, lockKey, joinPoint);
        }

        // 执行业务方法
        try {
            return joinPoint.proceed();
        } finally {
            // 释放锁
            lockService.unlock(lockResult);
        }
    }

    /**
     * 生成锁 key
     */
    private String generateLockKey(ProceedingJoinPoint joinPoint, DistributedLock lockAnnotation, Method method) {
        String key;
        String lockKey = lockAnnotation.key();

        // 优先使用 SpEL 表达式
        if (lockKey.contains("#") || lockKey.contains("'")) {
            key = spelKeyGenerator.generateKey(lockKey, method, joinPoint.getArgs());
        } else if (lockKey.isEmpty()) {
            // 如果没有指定 key，尝试从 @LockKey 注解获取
            key = extractKeyFromParameters(method, joinPoint.getArgs());
        } else {
            // 使用固定 key
            key = lockKey;
        }

        // 添加前缀
        if (!lockAnnotation.prefix().isEmpty()) {
            key = lockAnnotation.prefix() + ":" + key;
        }

        return key;
    }

    /**
     * 从方法参数的 @LockKey 注解提取 key
     */
    private String extractKeyFromParameters(Method method, Object[] args) {
        Parameter[] parameters = method.getParameters();
        for (int i = 0; i < parameters.length; i++) {
            if (parameters[i].isAnnotationPresent(LockKey.class)) {
                LockKey lockKeyAnnotation = parameters[i].getAnnotation(LockKey.class);
                Object arg = args[i];

                if (lockKeyAnnotation.value().isEmpty()) {
                    return String.valueOf(arg);
                }

                // 从对象中提取字段值
                return spelKeyGenerator.extractFieldValue(arg, lockKeyAnnotation.value());
            }
        }
        throw new LockException("未指定锁 key，且未找到 @LockKey 参数");
    }

    /**
     * 处理获取锁失败的情况
     */
    private Object handleLockFailure(DistributedLock lockAnnotation, String lockKey, ProceedingJoinPoint joinPoint) throws Throwable {
        FailStrategy strategy = lockAnnotation.failStrategy();

        switch (strategy) {
            case CONTINUE:
                log.warn("获取锁失败但继续执行: {}", lockKey);
                return joinPoint.proceed();

            case CUSTOM:
                if (lockFailureHandler != null) {
                    return lockFailureHandler.handle(lockKey, joinPoint);
                }
                log.error("未配置自定义失败处理器，回退到 FAIL_FAST");
                throw new LockTimeoutException(lockAnnotation.errorMessage() + ": " + lockKey);

            case FAIL_FAST:
            default:
                throw new LockTimeoutException(lockAnnotation.errorMessage() + ": " + lockKey);
        }
    }
}
