package com.demo.lock.core;

import com.demo.lock.enums.LockType;
import lombok.Builder;
import lombok.Data;

import java.util.concurrent.TimeUnit;

/**
 * 锁信息封装
 */
@Data
@Builder
public class LockInfo {
    /**
     * 锁的完整 key
     */
    private String lockKey;

    /**
     * 锁类型
     */
    private LockType lockType;

    /**
     * 等待时间
     */
    private long waitTime;

    /**
     * 持有时间
     */
    private long leaseTime;

    /**
     * 时间单位
     */
    private TimeUnit timeUnit;

    /**
     * 是否获取到锁
     */
    private boolean acquired;

    /**
     * 获取锁的线程
     */
    private String threadName;

    /**
     * 获取锁的时间戳
     */
    private long acquireTime;
}
