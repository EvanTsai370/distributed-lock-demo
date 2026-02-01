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
