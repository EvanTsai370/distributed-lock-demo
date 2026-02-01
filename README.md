# Redisson 分布式锁 Demo 使用说明

本文档用于说明本项目的使用方法，并给出注解方式与编程方式的适用场景。

## 1. 使用方法

### 1.1 添加依赖

本项目已经在 `pom.xml` 中配置好依赖，如需集成到其他项目，可参考以下依赖：

```xml
<dependency>
    <groupId>com.demo</groupId>
    <artifactId>distributed-lock-demo</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

### 1.2 配置示例

```yaml
redisson:
  lock:
    enabled: true
    default-prefix: myapp
    default-wait-time: 3
    default-lease-time: 30
    metrics-enabled: false
```

> 说明：当前示例中 `RedissonClientConfig` 使用单机 Redis（`127.0.0.1:6379`）。如需集群或哨兵模式，请自行扩展 Redisson 配置。

### 1.3 注解方式使用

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

### 1.4 编程方式使用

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

## 2. 何时使用注解，何时使用编程方式

### 2.1 适合使用注解的场景

- **方法级别的幂等/互斥**：只需要对整个方法做互斥控制，锁逻辑与业务逻辑分离。
- **锁参数简单且稳定**：可以通过 SpEL 或 `@LockKey` 直接表达锁 key。
- **统一治理**：希望通过 AOP 统一处理失败策略、日志、异常。
- **团队规范化**：减少样板代码，降低使用门槛。

### 2.2 适合使用编程方式的场景

- **锁粒度需要精细控制**：只想锁定业务中的某一段代码，而不是整个方法。
- **多段锁/多把锁组合**：需要根据业务逻辑动态拼装 key 或多把锁协同。
- **复杂失败处理**：需要在获取锁失败时进行更复杂的回退、补偿或分支逻辑。
- **性能敏感**：避免 AOP 带来的切面开销，或需要显式控制锁生命周期。

### 2.3 简单结论

- **注解方式**：适合“锁定一个方法”的大多数场景，开发效率高。
- **编程方式**：适合“锁定关键代码段”的复杂场景，可控性更高。

## 3. 注意事项

- 本示例默认使用本地 Redis，请确保 `127.0.0.1:6379` 可用。
- 若需要集群/哨兵，请修改 `RedissonClientConfig`。
- `@DistributedLock` 支持 SpEL，建议在编译时开启参数名保留（本项目已配置）。
