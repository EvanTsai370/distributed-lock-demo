package com.demo.lock.handler;

import com.demo.lock.exception.LockTimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;

/**
 * 默认获取锁失败处理器
 */
@Slf4j
public class DefaultLockFailureHandler implements LockFailureHandler {

    @Override
    public Object handle(String lockKey, ProceedingJoinPoint joinPoint) {
        log.warn("自定义失败处理器执行，获取锁失败: {}", lockKey);
        throw new LockTimeoutException("获取锁失败: " + lockKey);
    }
}
