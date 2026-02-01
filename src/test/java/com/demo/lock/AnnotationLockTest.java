package com.demo.lock;

import com.demo.lock.annotation.DistributedLock;
import com.demo.lock.exception.LockTimeoutException;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 注解方式测试（需要本地 Redis）
 */
@Disabled("需要本地 Redis 环境")
@SpringBootTest(classes = TestApplication.class)
class AnnotationLockTest {

    @Resource
    private TestService testService;

    @Test
    void testAnnotationLock() {
        String userId = "user123";
        assertDoesNotThrow(() -> testService.updateUser(userId, new UserDTO()));
    }

    @Test
    void testAnnotationLockTimeout() throws InterruptedException {
        String userId = "user456";

        CompletableFuture<Void> future1 = CompletableFuture.runAsync(() ->
                testService.longRunningTask(userId)
        );

        // 等待一下确保第一个锁被获取
        Thread.sleep(100);

        // 第二个调用应该抛出超时异常
        assertThrows(LockTimeoutException.class, () ->
                testService.updateUser(userId, new UserDTO())
        );

        future1.join();
    }

    @Service
    static class TestService {

        @DistributedLock(key = "#userId", prefix = "user:update")
        public void updateUser(String userId, UserDTO dto) {
            // 业务逻辑
        }

        @DistributedLock(key = "#userId", prefix = "user:task", leaseTime = 5)
        public void longRunningTask(String userId) {
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    static class UserDTO {
    }
}
