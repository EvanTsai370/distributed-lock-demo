package com.demo.lock.handler;

import org.aspectj.lang.ProceedingJoinPoint;

/**
 * 获取锁失败处理器接口
 */
public interface LockFailureHandler {

    /**
     * 自定义失败处理逻辑
     *
     * @param lockKey   锁 key
     * @param joinPoint 切面连接点
     * @return 业务方法的返回值
     * @throws Throwable 异常
     */
    Object handle(String lockKey, ProceedingJoinPoint joinPoint) throws Throwable;
}
