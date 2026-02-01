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
