package com.distributed.lock.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.concurrent.atomic.AtomicLong;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LockContentionStats {

    private String lockName;

    private String groupId;

    private AtomicLong totalAcquireAttempts = new AtomicLong(0);

    private AtomicLong successfulAcquires = new AtomicLong(0);

    private AtomicLong failedAcquires = new AtomicLong(0);

    private AtomicLong totalWaitTimeMs = new AtomicLong(0);

    private AtomicLong maxWaitTimeMs = new AtomicLong(0);

    private volatile long lastAcquireTime;

    public double getContentionRate() {
        long total = totalAcquireAttempts.get();
        if (total == 0) return 0.0;
        return (double) failedAcquires.get() / total * 100;
    }

    public double getAvgWaitTimeMs() {
        long success = successfulAcquires.get();
        if (success == 0) return 0.0;
        return (double) totalWaitTimeMs.get() / success;
    }

    public void recordAcquire(boolean success, long waitTimeMs) {
        totalAcquireAttempts.incrementAndGet();
        if (success) {
            successfulAcquires.incrementAndGet();
            totalWaitTimeMs.addAndGet(waitTimeMs);
            maxWaitTimeMs.updateAndGet(current -> Math.max(current, waitTimeMs));
        } else {
            failedAcquires.incrementAndGet();
        }
        lastAcquireTime = System.currentTimeMillis();
    }
}
