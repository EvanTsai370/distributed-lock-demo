package com.demo.lock;

import com.demo.lock.core.LockResult;
import com.demo.lock.core.LockService;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import jakarta.annotation.Resource;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分布式锁单元测试（需要本地 Redis）
 */
@Disabled("需要本地 Redis 环境")
@SpringBootTest(classes = TestApplication.class)
class DistributedLockTest {

    @Resource
    private LockService lockService;

    @Test
    void testLockAndUnlock() {
        String lockKey = "test:lock:" + UUID.randomUUID();

        // 获取锁
        LockResult result = lockService.lock(lockKey, 30, TimeUnit.SECONDS);
        assertTrue(result.isSuccess());

        // 验证锁被 hold
        assertTrue(lockService.isLocked(lockKey));

        // 释放锁
        lockService.unlock(result);

        // 验证锁已释放
        assertFalse(lockService.isLocked(lockKey));
    }
}
