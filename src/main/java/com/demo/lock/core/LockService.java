package com.demo.lock.core;

import com.demo.lock.enums.LockType;

import java.util.concurrent.TimeUnit;

/**
 * 分布式锁服务接口（编程式使用）
 */
public interface LockService {

    /**
     * 获取锁（阻塞直到获取成功）
     *
     * @param lockKey 锁 key
     * @return 锁结果
     */
    LockResult lock(String lockKey);

    /**
     * 获取锁（带超时）
     *
     * @param lockKey   锁 key
     * @param leaseTime 持有时间
     * @param timeUnit  时间单位
     * @return 锁结果
     */
    LockResult lock(String lockKey, long leaseTime, TimeUnit timeUnit);

    /**
     * 尝试获取锁
     *
     * @param lockKey   锁 key
     * @param waitTime  等待时间
     * @param leaseTime 持有时间
     * @param timeUnit  时间单位
     * @return 锁结果
     */
    LockResult tryLock(String lockKey, long waitTime, long leaseTime, TimeUnit timeUnit);

    /**
     * 尝试获取锁（指定锁类型）
     *
     * @param lockKey   锁 key
     * @param lockType  锁类型
     * @param waitTime  等待时间
     * @param leaseTime 持有时间
     * @param timeUnit  时间单位
     * @return 锁结果
     */
    LockResult tryLock(String lockKey, LockType lockType, long waitTime, long leaseTime, TimeUnit timeUnit);

    /**
     * 释放锁
     *
     * @param lockResult 锁结果
     */
    void unlock(LockResult lockResult);

    /**
     * 检查锁是否被持有
     *
     * @param lockKey 锁 key
     * @return true 如果锁被持有
     */
    boolean isLocked(String lockKey);
}
