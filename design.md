# Redisson 分布式锁实现设计文档

> **目标读者**: Codex AI / 开发者  
> **文档用途**: 提供完整的技术设计，用于实现一个生产级的 Redisson 分布式锁组件  
> **设计原则**: 简洁、灵活、可扩展、生产可用

---

## 📋 项目概述

### 设计目标

创建一个基于 Redisson 的分布式锁组件，满足以下要求：

1. **双模式支持**: 同时支持声明式（注解）和编程式两种使用方式
2. **生产级质量**: 完善的错误处理、日志、监控支持
3. **高度灵活**: 支持多种锁类型、失败策略、超时配置
4. **开箱即用**: Spring Boot Starter 模式，自动配置
5. **最佳实践**: 借鉴业界优秀设计，避免常见陷阱

### 借鉴 pmhub 项目的优点

- ✅ **SpEL 表达式支持**: 动态构建锁 key
- ✅ **AOP 切面设计**: 业务逻辑与锁逻辑分离
- ✅ **丰富的配置参数**: tryTime, lockTime, fair 等
- ✅ **统一异常处理**: 标准化错误处理

### 改进创新点

- ✅ **更好的配置管理**: 避免三重注册问题，使用条件自动配置
- ✅ **失败策略模式**: 支持快速失败、阻塞等待、自定义回调
- ✅ **锁降级机制**: Redis 不可用时的降级策略
- ✅ **监控和指标**: 集成 Micrometer 监控
- ✅ **更完善的测试**: 单元测试 + 集成测试 + 并发测试

---

## 🏗️ 技术架构

### 项目结构

```
redisson-lock-spring-boot-starter/
├── src/main/java/com/demo/lock/
│   ├── annotation/              # 注解定义
│   │   ├── DistributedLock.java
│   │   └── LockKey.java
│   ├── aspect/                  # AOP 切面
│   │   └── DistributedLockAspect.java
│   ├── core/                    # 核心接口和实现
│   │   ├── LockService.java             # 编程式接口
│   │   ├── RedissonLockService.java     # Redisson 实现
│   │   ├── LockInfo.java                # 锁信息封装
│   │   └── LockResult.java              # 锁结果封装
│   ├── enums/                   # 枚举定义
│   │   ├── LockType.java        # 锁类型（公平锁/非公平锁/读写锁）
│   │   └── FailStrategy.java    # 失败策略
│   ├── exception/               # 异常定义
│   │   ├── LockException.java
│   │   └── LockTimeoutException.java
│   ├── config/                  # 配置类
│   │   ├── RedissonLockAutoConfiguration.java
│   │   ├── RedissonLockProperties.java
│   │   └── RedissonClientConfig.java
│   ├── handler/                 # 处理器
│   │   ├── LockFailureHandler.java      # 失败处理器接口
│   │   └── DefaultLockFailureHandler.java
│   └── util/                    # 工具类
│       └── SpelKeyGenerator.java
├── src/main/resources/
│   └── META-INF/
│       └── spring/
│           └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
└── src/test/java/               # 测试用例
    ├── unit/                    # 单元测试
    ├── integration/             # 集成测试
    └── concurrent/              # 并发测试
```

### 技术栈

- **Spring Boot**: 3.x
- **Redisson**: 3.27.x+
- **Spring AOP**: 切面编程
- **SpEL**: 表达式语言
- **SLF4J + Logback**: 日志
- **JUnit 5 + Mockito**: 测试

---

## 🎯 核心组件设计

### 1. 注解定义

#### @DistributedLock 主注解

```java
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
    String key();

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
```

#### @LockKey 参数标记注解（可选）

```java
package com.demo.lock.annotation;

import java.lang.annotation.*;

/**
 * 标记方法参数作为锁 key 的一部分
 * 当不想用 SpEL 时的简化方案
 * 
 * @DistributedLock(prefix = "user:update")
 * public void updateUser(@LockKey String userId, UserDTO dto) { ... }
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface LockKey {
    /**
     * 字段名，用于从对象中提取值
     * 示例: @LockKey("id") User user
     */
    String value() default "";
}
```

---

### 2. 枚举定义

#### LockType - 锁类型

```java
package com.demo.lock.enums;

/**
 * 锁类型枚举
 */
public enum LockType {
    /**
     * 可重入锁（默认）
     */
    REENTRANT,

    /**
     * 公平锁
     */
    FAIR,

    /**
     * 读锁
     */
    READ,

    /**
     * 写锁
     */
    WRITE,

    /**
     * 红锁（多个 Redis 实例）
     */
    RED_LOCK
}
```

#### FailStrategy - 失败策略

```java
package com.demo.lock.enums;

/**
 * 获取锁失败时的处理策略
 */
public enum FailStrategy {
    /**
     * 快速失败 - 抛出异常（默认）
     */
    FAIL_FAST,

    /**
     * 静默失败 - 继续执行业务方法（不推荐）
     */
    CONTINUE,

    /**
     * 自定义处理 - 调用自定义失败处理器
     */
    CUSTOM
}
```

---

### 3. 核心接口和类

#### LockInfo - 锁信息封装

```java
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
```

#### LockResult - 锁操作结果

```java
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
```

#### LockService - 编程式接口

```java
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
     * @param lockKey  锁 key
     * @param waitTime 等待时间
     * @param leaseTime 持有时间
     * @param timeUnit 时间单位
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
```

#### RedissonLockService - Redisson 实现

```java
package com.demo.lock.core;

import com.demo.lock.enums.LockType;
import com.demo.lock.exception.LockException;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.*;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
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
                log.debug("Successfully acquired lock: {}", lockKey);
                return LockResult.success(lock, lockInfo);
            } else {
                log.warn("Failed to acquire lock: {}, waitTime={}ms", lockKey, timeUnit.toMillis(waitTime));
                return LockResult.failure("Lock acquisition timeout", lockInfo);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Lock acquisition interrupted: {}", lockKey, e);
            return LockResult.failure("Lock acquisition interrupted", lockInfo);
        } catch (Exception e) {
            log.error("Lock acquisition error: {}", lockKey, e);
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
                log.debug("Successfully released lock: {}", lockResult.getLockInfo().getLockKey());
            } else {
                log.warn("Lock not held by current thread: {}", lockResult.getLockInfo().getLockKey());
            }
        } catch (Exception e) {
            log.error("Failed to release lock: {}", lockResult.getLockInfo().getLockKey(), e);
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
            case REENTRANT:
            default:
                return redissonClient.getLock(lockKey);
        }
    }
}
```

---

### 4. AOP 切面实现

#### DistributedLockAspect

```java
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
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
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

    @Resource(required = false)
    private LockFailureHandler lockFailureHandler;

    @Around("@annotation(com.demo.lock.annotation.DistributedLock)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        DistributedLock lockAnnotation = method.getAnnotation(DistributedLock.class);

        // 生成锁 key
        String lockKey = generateLockKey(joinPoint, lockAnnotation, method);
        
        log.debug("Attempting to acquire lock: {}", lockKey);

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

        // 优先使用 SpEL 表达式
        if (lockAnnotation.key().contains("#") || lockAnnotation.key().contains("'")) {
            key = spelKeyGenerator.generateKey(lockAnnotation.key(), method, joinPoint.getArgs());
        } else if (lockAnnotation.key().isEmpty()) {
            // 如果没有指定 key，尝试从 @LockKey 注解获取
            key = extractKeyFromParameters(method, joinPoint.getArgs());
        } else {
            // 使用固定 key
            key = lockAnnotation.key();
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
                } else {
                    // 从对象中提取字段值
                    return spelKeyGenerator.extractFieldValue(arg, lockKeyAnnotation.value());
                }
            }
        }
        throw new LockException("No lock key specified and no @LockKey parameter found");
    }

    /**
     * 处理获取锁失败的情况
     */
    private Object handleLockFailure(DistributedLock lockAnnotation, String lockKey, ProceedingJoinPoint joinPoint) throws Throwable {
        FailStrategy strategy = lockAnnotation.failStrategy();

        switch (strategy) {
            case CONTINUE:
                log.warn("Failed to acquire lock but continuing execution: {}", lockKey);
                return joinPoint.proceed();

            case CUSTOM:
                if (lockFailureHandler != null) {
                    return lockFailureHandler.handle(lockKey, joinPoint);
                } else {
                    log.error("Custom failure handler not configured, falling back to FAIL_FAST");
                    throw new LockTimeoutException(lockAnnotation.errorMessage() + ": " + lockKey);
                }

            case FAIL_FAST:
            default:
                throw new LockTimeoutException(lockAnnotation.errorMessage() + ": " + lockKey);
        }
    }
}
```

---

### 5. SpEL 工具类

#### SpelKeyGenerator

```java
package com.demo.lock.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * SpEL 表达式 key 生成器
 */
@Slf4j
@Component
public class SpelKeyGenerator {

    private final ExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();

    /**
     * 根据 SpEL 表达式生成 key
     */
    public String generateKey(String spel, Method method, Object[] args) {
        String[] parameterNames = nameDiscoverer.getParameterNames(method);
        if (parameterNames == null || parameterNames.length == 0) {
            log.warn("No parameter names found for method: {}", method.getName());
            return spel;
        }

        EvaluationContext context = new StandardEvaluationContext();
        
        // 设置参数变量
        for (int i = 0; i < parameterNames.length; i++) {
            context.setVariable(parameterNames[i], args[i]);
            // 同时支持 #p0, #p1 这种方式
            context.setVariable("p" + i, args[i]);
        }

        try {
            Expression expression = parser.parseExpression(spel);
            Object value = expression.getValue(context);
            return value != null ? value.toString() : "";
        } catch (Exception e) {
            log.error("Failed to parse SpEL expression: {}", spel, e);
            throw new IllegalArgumentException("Invalid SpEL expression: " + spel, e);
        }
    }

    /**
     * 从对象中提取字段值
     */
    public String extractFieldValue(Object obj, String fieldName) {
        if (obj == null) {
            return "";
        }

        try {
            Field field = obj.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            Object value = field.get(obj);
            return value != null ? value.toString() : "";
        } catch (Exception e) {
            log.error("Failed to extract field value: {} from {}", fieldName, obj.getClass(), e);
            return "";
        }
    }
}
```

---

### 6. 异常定义

```java
package com.demo.lock.exception;

/**
 * 分布式锁基础异常
 */
public class LockException extends RuntimeException {
    public LockException(String message) {
        super(message);
    }

    public LockException(String message, Throwable cause) {
        super(message, cause);
    }
}

/**
 * 锁超时异常
 */
public class LockTimeoutException extends LockException {
    public LockTimeoutException(String message) {
        super(message);
    }
}
```

---

### 7. 配置和自动装配

#### RedissonLockProperties

```java
package com.demo.lock.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Redisson 锁配置属性
 */
@Data
@ConfigurationProperties(prefix = "redisson.lock")
public class RedissonLockProperties {

    /**
     * 是否启用分布式锁
     */
    private boolean enabled = true;

    /**
     * 默认锁前缀
     */
    private String defaultPrefix = "lock";

    /**
     * 默认等待时间（秒）
     */
    private long defaultWaitTime = 0;

    /**
     * 默认持有时间（秒）
     */
    private long defaultLeaseTime = 30;

    /**
     * 是否启用监控
     */
    private boolean metricsEnabled = false;
}
```

#### RedissonClientConfig

```java
package com.demo.lock.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson 客户端配置
 */
@Configuration
@ConditionalOnProperty(prefix = "redisson.lock", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedissonClientConfig {

    @Bean
    @ConditionalOnMissingBean
    public RedissonClient redissonClient() {
        Config config = new Config();
        // 单机模式配置
        config.useSingleServer()
                .setAddress("redis://127.0.0.1:6379")
                .setConnectionPoolSize(10)
                .setConnectionMinimumIdleSize(5)
                .setDatabase(0);

        return Redisson.create(config);
    }
}
```

#### RedissonLockAutoConfiguration

```java
package com.demo.lock.config;

import com.demo.lock.aspect.DistributedLockAspect;
import com.demo.lock.core.LockService;
import com.demo.lock.core.RedissonLockService;
import com.demo.lock.handler.DefaultLockFailureHandler;
import com.demo.lock.handler.LockFailureHandler;
import com.demo.lock.util.SpelKeyGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson 分布式锁自动配置
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(RedissonLockProperties.class)
@ConditionalOnProperty(prefix = "redisson.lock", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedissonLockAutoConfiguration {

    public RedissonLockAutoConfiguration() {
        log.info("Redisson Distributed Lock Auto Configuration Initialized");
    }

    @Bean
    @ConditionalOnMissingBean
    public LockService lockService() {
        return new RedissonLockService();
    }

    @Bean
    @ConditionalOnMissingBean
    public SpelKeyGenerator spelKeyGenerator() {
        return new SpelKeyGenerator();
    }

    @Bean
    @ConditionalOnMissingBean
    public DistributedLockAspect distributedLockAspect() {
        return new DistributedLockAspect();
    }

    @Bean
    @ConditionalOnMissingBean
    public LockFailureHandler lockFailureHandler() {
        return new DefaultLockFailureHandler();
    }
}
```

#### Spring Boot 3 自动配置文件

`src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`:

```
com.demo.lock.config.RedissonClientConfig
com.demo.lock.config.RedissonLockAutoConfiguration
```

---

## 📝 使用示例

### 1. 添加依赖

```xml
<dependency>
    <groupId>com.demo</groupId>
    <artifactId>redisson-lock-spring-boot-starter</artifactId>
    <version>1.0.0</version>
</dependency>
```

### 2. 配置文件

```yaml
redisson:
  lock:
    enabled: true
    default-prefix: myapp
    default-wait-time: 3
    default-lease-time: 30
    metrics-enabled: true

# Redisson 客户端配置（可选，如果已有配置可跳过）
spring:
  redis:
    host: localhost
    port: 6379
    database: 0
```

### 3. 注解方式使用

```java
@Service
public class UserService {

    // 基础用法
    @DistributedLock(key = "#userId", prefix = "user:update")
    public void updateUser(String userId, UserDTO dto) {
        // 业务逻辑
    }

    // 使用 @LockKey
    @DistributedLock(prefix = "order:create")
    public void createOrder(@LockKey String orderId, OrderDTO order) {
        // 业务逻辑
    }

    // 对象字段作为 key
    @DistributedLock(key = "#user.id", prefix = "user:login")
    public void login(User user) {
        // 业务逻辑
    }

    // 组合 key
    @DistributedLock(key = "#userId + ':' + #productId", prefix = "purchase")
    public void purchase(String userId, String productId) {
        // 业务逻辑
    }

    // 尝试获取锁，失败快速返回
    @DistributedLock(
        key = "#orderId",
        prefix = "order:pay",
        waitTime = 3,
        leaseTime = 10,
        timeUnit = TimeUnit.SECONDS,
        failStrategy = FailStrategy.FAIL_FAST,
        errorMessage = "订单支付处理中，请稍后重试"
    )
    public void payOrder(String orderId) {
        // 业务逻辑
    }

    // 公平锁
    @DistributedLock(
        key = "#taskId",
        type = LockType.FAIR,
        waitTime = 5
    )
    public void processTask(String taskId) {
        // 业务逻辑
    }

    // 读锁
    @DistributedLock(
        key = "#documentId",
        type = LockType.READ,
        prefix = "doc"
    )
    public Document readDocument(String documentId) {
        // 读操作
    }

    // 写锁
    @DistributedLock(
        key = "#documentId",
        type = LockType.WRITE,
        prefix = "doc"
    )
    public void writeDocument(String documentId, String content) {
        // 写操作
    }
}
```

### 4. 编程方式使用

```java
@Service
public class OrderService {

    @Resource
    private LockService lockService;

    public void processOrder(String orderId) {
        String lockKey = "order:process:" + orderId;
        LockResult lockResult = null;

        try {
            // 尝试获取锁
            lockResult = lockService.tryLock(lockKey, 0, 30, TimeUnit.SECONDS);

            if (!lockResult.isSuccess()) {
                log.warn("订单处理中，请稍后重试: {}", orderId);
                throw new BizException("订单处理中，请稍后重试");
            }

            // 业务逻辑
            doProcessOrder(orderId);

        } finally {
            // 释放锁
            lockService.unlock(lockResult);
        }
    }

    public void complexProcess(String orderId) {
        // 前置逻辑（不需要锁）
        validateOrder(orderId);

        // 只锁关键部分
        String lockKey = "order:" + orderId;
        LockResult lockResult = lockService.tryLock(
            lockKey,
            LockType.REENTRANT,
            0,
            30,
            TimeUnit.SECONDS
        );

        if (!lockResult.isSuccess()) {
            throw new BizException("获取锁失败");
        }

        try {
            // 核心业务逻辑
            updateOrderStatus(orderId);
        } finally {
            lockService.unlock(lockResult);
        }

        // 后置逻辑（不需要锁）
        sendNotification(orderId);
    }
}
```

---

## 🧪 测试用例设计

### 1. 单元测试

```java
@SpringBootTest
class DistributedLockTest {

    @Resource
    private LockService lockService;

    @Test
    void testLockAndUnlock() {
        String lockKey = "test:lock:" + UUID.randomUUID();
        
        // 获取锁
        LockResult result = lockService.lock(lockKey, 30, TimeUnit.SECONDS);
        assertTrue(result.isSuccess());
        
        // 验证锁被hold
        assertTrue(lockService.isLocked(lockKey));
        
        // 释放锁
        lockService.unlock(result);
        
        // 验证锁已释放
        assertFalse(lockService.isLocked(lockKey));
    }

    @Test
    void testTryLockTimeout() {
        String lockKey = "test:timeout:" + UUID.randomUUID();
        
        // 第一个线程获取锁
        LockResult result1 = lockService.lock(lockKey, 30, TimeUnit.SECONDS);
        assertTrue(result1.isSuccess());
        
        // 第二个线程尝试获取锁（应该失败）
        LockResult result2 = lockService.tryLock(lockKey, 0, 30, TimeUnit.SECONDS);
        assertFalse(result2.isSuccess());
        
        // 释放锁
        lockService.unlock(result1);
    }
}
```

### 2. 并发测试

```java
@SpringBootTest
class ConcurrentLockTest {

    @Resource
    private LockService lockService;

    @Test
    void testConcurrentAccess() throws InterruptedException {
        String lockKey = "test:concurrent:" + UUID.randomUUID();
        AtomicInteger counter = new AtomicInteger(0);
        int threadCount = 10;
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            new Thread(() -> {
                LockResult result = lockService.lock(lockKey, 10, TimeUnit.SECONDS);
                try {
                    // 模拟并发操作
                    int current = counter.get();
                    Thread.sleep(10);
                    counter.set(current + 1);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    lockService.unlock(result);
                    latch.countDown();
                }
            }).start();
        }

        latch.await(30, TimeUnit.SECONDS);
        assertEquals(threadCount, counter.get());
    }
}
```

### 3. 注解测试

```java
@SpringBootTest
class AnnotationLockTest {

    @Resource
    private TestService testService;

    @Test
    void testAnnotationLock() {
        String userId = "user123";
        
        // 正常执行
        assertDoesNotThrow(() -> testService.updateUser(userId, new UserDTO()));
    }

    @Test
    void testAnnotationLockTimeout() {
        String userId = "user456";
        
        // 第一个调用获取锁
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
}

@Service
class TestService {
    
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
```

---

## 📦 项目依赖

### pom.xml

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 
         http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>com.demo</groupId>
    <artifactId>redisson-lock-spring-boot-starter</artifactId>
    <version>1.0.0</version>
    <packaging>jar</packaging>

    <name>Redisson Distributed Lock Starter</name>
    <description>Spring Boot Starter for Redisson Distributed Lock</description>

    <properties>
        <java.version>17</java.version>
        <spring.boot.version>3.2.0</spring.boot.version>
        <redisson.version>3.27.0</redisson.version>
    </properties>

    <dependencies>
        <!-- Spring Boot -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter</artifactId>
            <version>${spring.boot.version}</version>
        </dependency>

        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-aop</artifactId>
            <version>${spring.boot.version}</version>
        </dependency>

        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-configuration-processor</artifactId>
            <version>${spring.boot.version}</version>
            <optional>true</optional>
        </dependency>

        <!-- Redisson -->
        <dependency>
            <groupId>org.redisson</groupId>
            <artifactId>redisson-spring-boot-starter</artifactId>
            <version>${redisson.version}</version>
        </dependency>

        <!-- Lombok -->
        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
            <scope>provided</scope>
        </dependency>

        <!-- 测试依赖 -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <version>${spring.boot.version}</version>
            <scope>test</scope>
        </dependency>
    </dependencies>
</project>
```

---

## 🎨 高级特性（可选扩展）

### 1. 自定义失败处理器

```java
@Component
public class CustomLockFailureHandler implements LockFailureHandler {
    
    @Override
    public Object handle(String lockKey, ProceedingJoinPoint joinPoint) throws Throwable {
        // 自定义失败处理逻辑
        log.warn("Custom handling for lock failure: {}", lockKey);
        
        // 可以返回默认值、抛出异常、或者其他逻辑
        return null;
    }
}
```

### 2. 监控集成（Micrometer）

```java
@Component
public class LockMetrics {
    
    private final MeterRegistry meterRegistry;
    
    public void recordLockAcquisition(String lockKey, boolean success, long duration) {
        Counter.builder("distributed.lock.acquisitions")
            .tag("key", lockKey)
            .tag("success", String.valueOf(success))
            .register(meterRegistry)
            .increment();
            
        Timer.builder("distributed.lock.duration")
            .tag("key", lockKey)
            .register(meterRegistry)
            .record(duration, TimeUnit.MILLISECONDS);
    }
}
```

---

## ✅ 实现检查清单

### 核心功能
- [ ] `@DistributedLock` 注解定义
- [ ] `LockService` 接口和实现
- [ ] `DistributedLockAspect` AOP 切面
- [ ] `SpelKeyGenerator` SpEL 支持
- [ ] 异常类定义

### 配置和自动装配
- [ ] `RedissonLockProperties` 配置属性
- [ ] `RedissonLockAutoConfiguration` 自动配置
- [ ] `RedissonClientConfig` 客户端配置
- [ ] Spring Boot 3 自动配置文件

### 测试用例
- [ ] 单元测试
- [ ] 并发测试
- [ ] 注解集成测试

### 文档
- [ ] README.md
- [ ] 使用示例
- [ ] API 文档

---

## 📚 参考资料

- [Redisson 官方文档](https://github.com/redisson/redisson/wiki)
- [Spring AOP 文档](https://docs.spring.io/spring-framework/reference/core/aop.html)
- [SpEL 表达式文档](https://docs.spring.io/spring-framework/reference/core/expressions.html)

---

## 🎯 总结

本设计文档提供了一个完整的、生产级的 Redisson 分布式锁实现方案，包括：

1. ✅ **注解方式** - 声明式，简洁优雅
2. ✅ **编程方式** - 命令式，灵活可控
3. ✅ **完善的配置** - Spring Boot 自动配置
4. ✅ **丰富的功能** - 多种锁类型、失败策略
5. ✅ **生产可用** - 完整的错误处理、日志、监控
6. ✅ **易于测试** - 完整的测试用例

Codex 可以根据此文档实现所有功能，每个组件都有清晰的职责和完整的代码示例。
