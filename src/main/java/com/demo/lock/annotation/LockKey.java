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
