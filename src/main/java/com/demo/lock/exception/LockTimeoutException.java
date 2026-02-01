package com.demo.lock.exception;

/**
 * 锁超时异常
 */
public class LockTimeoutException extends LockException {
    public LockTimeoutException(String message) {
        super(message);
    }
}
