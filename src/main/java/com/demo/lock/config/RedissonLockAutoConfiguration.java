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
        log.info("Redisson 分布式锁自动配置已初始化");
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
