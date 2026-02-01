package com.demo.lock.core;

import lombok.Data;
import org.redisson.api.RLock;

/**
 * 锁操作结果封装
 */
@Data
public class LockResult {
    /**
     * 是否成功获取锁
     */
    private boolean success;

    /**
     * Redisson 锁对象
     */
    private RLock lock;

    /**
     * 锁信息
     */
    private LockInfo lockInfo;

    /**
     * 失败原因
     */
    private String failureReason;

    public static LockResult success(RLock lock, LockInfo lockInfo) {
        LockResult result = new LockResult();
        result.setSuccess(true);
        result.setLock(lock);
        result.setLockInfo(lockInfo);
        return result;
    }

    public static LockResult failure(String reason, LockInfo lockInfo) {
        LockResult result = new LockResult();
        result.setSuccess(false);
        result.setFailureReason(reason);
        result.setLockInfo(lockInfo);
        return result;
    }
}
