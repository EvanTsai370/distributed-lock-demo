package com.demo.lock.annotation;

import com.demo.lock.enums.FailStrategy;
import com.demo.lock.enums.LockType;

import java.lang.annotation.*;
import java.util.concurrent.TimeUnit;

/**
 * 分布式锁注解
 *
 * 使用示例:
 * @DistributedLock(key = "#userId", prefix = "user:update")
 * public void updateUser(String userId, UserDTO dto) { ... }
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DistributedLock {

    /**
     * 锁的 key，支持 SpEL 表达式
     *
     * 示例:
     * - "#userId"
     * - "#user.id"
     * - "#p0" (第一个参数)
     * - "'固定值'"
     * - "#userId + ':' + #orderId"
     */
    String key() default "";

    /**
     * 锁 key 的前缀
     * 最终 key = prefix + ":" + key
     */
    String prefix() default "";

    /**
     * 锁类型
     */
    LockType type() default LockType.REENTRANT;

    /**
     * 等待锁的最长时间（尝试获取锁的超时时间）
     * -1 表示一直等待
     * 0 表示不等待，获取不到立即返回
     */
    long waitTime() default 0;

    /**
     * 锁的持有时间（自动释放时间）
     * -1 表示不自动释放（需要手动释放或看门狗）
     */
    long leaseTime() default 30;

    /**
     * 时间单位
     */
    TimeUnit timeUnit() default TimeUnit.SECONDS;

    /**
     * 获取锁失败时的策略
     */
    FailStrategy failStrategy() default FailStrategy.FAIL_FAST;

    /**
     * 自定义错误消息（当获取锁失败时）
     */
    String errorMessage() default "Failed to acquire distributed lock";
}
