package com.demo.lock.core;

import com.demo.lock.enums.LockType;
import com.demo.lock.exception.LockException;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.concurrent.TimeUnit;

/**
 * Redisson 分布式锁服务实现
 */
@Slf4j
@Service
public class RedissonLockService implements LockService {

    @Resource
    private RedissonClient redissonClient;

    @Override
    public LockResult lock(String lockKey) {
        return lock(lockKey, -1, TimeUnit.SECONDS);
    }

    @Override
    public LockResult lock(String lockKey, long leaseTime, TimeUnit timeUnit) {
        return tryLock(lockKey, LockType.REENTRANT, -1, leaseTime, timeUnit);
    }

    @Override
    public LockResult tryLock(String lockKey, long waitTime, long leaseTime, TimeUnit timeUnit) {
        return tryLock(lockKey, LockType.REENTRANT, waitTime, leaseTime, timeUnit);
    }

    @Override
    public LockResult tryLock(String lockKey, LockType lockType, long waitTime, long leaseTime, TimeUnit timeUnit) {
        LockInfo lockInfo = LockInfo.builder()
                .lockKey(lockKey)
                .lockType(lockType)
                .waitTime(waitTime)
                .leaseTime(leaseTime)
                .timeUnit(timeUnit)
                .threadName(Thread.currentThread().getName())
                .build();

        try {
            RLock lock = getLock(lockKey, lockType);
            boolean acquired;

            if (waitTime == -1) {
                // 一直等待
                if (leaseTime == -1) {
                    lock.lock(); // 看门狗模式
                } else {
                    lock.lock(leaseTime, timeUnit);
                }
                acquired = true;
            } else {
                // 尝试获取
                acquired = lock.tryLock(waitTime, leaseTime, timeUnit);
            }

            if (acquired) {
                lockInfo.setAcquired(true);
                lockInfo.setAcquireTime(System.currentTimeMillis());
                log.debug("成功获取锁: {}", lockKey);
                return LockResult.success(lock, lockInfo);
            }

            log.warn("获取锁失败: {}, waitTime={}ms", lockKey, timeUnit.toMillis(waitTime));
            return LockResult.failure("Lock acquisition timeout", lockInfo);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("获取锁被中断: {}", lockKey, e);
            return LockResult.failure("Lock acquisition interrupted", lockInfo);
        } catch (Exception e) {
            log.error("获取锁异常: {}", lockKey, e);
            throw new LockException("Failed to acquire lock: " + lockKey, e);
        }
    }

    @Override
    public void unlock(LockResult lockResult) {
        if (lockResult == null || !lockResult.isSuccess() || lockResult.getLock() == null) {
            return;
        }

        RLock lock = lockResult.getLock();
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
                log.debug("成功释放锁: {}", lockResult.getLockInfo().getLockKey());
            } else {
                log.warn("当前线程未持有锁: {}", lockResult.getLockInfo().getLockKey());
            }
        } catch (Exception e) {
            log.error("释放锁失败: {}", lockResult.getLockInfo().getLockKey(), e);
        }
    }

    @Override
    public boolean isLocked(String lockKey) {
        RLock lock = redissonClient.getLock(lockKey);
        return lock.isLocked();
    }

    /**
     * 根据锁类型获取对应的锁对象
     */
    private RLock getLock(String lockKey, LockType lockType) {
        switch (lockType) {
            case FAIR:
                return redissonClient.getFairLock(lockKey);
            case READ:
                return redissonClient.getReadWriteLock(lockKey).readLock();
            case WRITE:
                return redissonClient.getReadWriteLock(lockKey).writeLock();
            case RED_LOCK:
                // 简化处理：演示项目中使用可重入锁替代红锁
                log.warn("RED_LOCK 未配置多实例，回退到 REENTRANT: {}", lockKey);
                return redissonClient.getLock(lockKey);
            case REENTRANT:
            default:
                return redissonClient.getLock(lockKey);
        }
    }
}
