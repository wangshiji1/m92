package com.distributed.lock.model;

import com.distributed.lock.enums.LockType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LockHolder {

    private String lockName;

    private String requestId;

    private LockType lockType;

    private long leaseTime;

    private TimeUnit timeUnit;

    private long acquireTime;

    private long expireTime;

    private boolean autoRenew;

    private int maxRenewCount;

    private AtomicInteger renewCount = new AtomicInteger(0);

    private long maxLockDurationMs;

    private long lastHeartbeatTime;

    private long heartbeatTimeoutMs;

    public boolean isExpired() {
        return System.currentTimeMillis() > expireTime;
    }

    public long getRemainingTime() {
        return Math.max(0, expireTime - System.currentTimeMillis());
    }

    public boolean canRenew() {
        if (maxRenewCount > 0 && renewCount.get() >= maxRenewCount) {
            return false;
        }
        if (maxLockDurationMs > 0) {
            long heldDuration = System.currentTimeMillis() - acquireTime;
            if (heldDuration >= maxLockDurationMs) {
                return false;
            }
        }
        if (heartbeatTimeoutMs > 0) {
            long sinceLastHeartbeat = System.currentTimeMillis() - lastHeartbeatTime;
            if (sinceLastHeartbeat > heartbeatTimeoutMs) {
                return false;
            }
        }
        return true;
    }

    public int incrementRenewCount() {
        return renewCount.incrementAndGet();
    }

    public void refreshHeartbeat() {
        this.lastHeartbeatTime = System.currentTimeMillis();
    }
}
