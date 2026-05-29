package com.distributed.lock.service;

import com.distributed.lock.config.LockProperties;
import com.distributed.lock.enums.LockType;
import com.distributed.lock.model.LockHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class LockRenewalService {

    @Autowired
    private LockProperties lockProperties;

    @Autowired
    private DistributedLockService distributedLockService;

    private final ConcurrentHashMap<String, LockHolder> activeLocks = new ConcurrentHashMap<>();

    private ScheduledExecutorService renewExecutor;

    @PostConstruct
    public void init() {
        if (lockProperties.isEnableAutoRenew()) {
            renewExecutor = Executors.newScheduledThreadPool(lockProperties.getRenewThreadPoolSize());
        }
    }

    @PreDestroy
    public void destroy() {
        if (renewExecutor != null && !renewExecutor.isShutdown()) {
            renewExecutor.shutdown();
        }
    }

    public void registerLock(LockHolder lockHolder) {
        String key = buildKey(lockHolder.getLockName(), lockHolder.getRequestId());
        lockHolder.setLastHeartbeatTime(System.currentTimeMillis());
        activeLocks.put(key, lockHolder);
        log.debug("Registered lock for auto-renewal: {}", key);
    }

    public void unregisterLock(String lockName, String requestId) {
        String key = buildKey(lockName, requestId);
        activeLocks.remove(key);
        log.debug("Unregistered lock from auto-renewal: {}", key);
    }

    public void refreshHeartbeat(String lockName, String requestId) {
        String key = buildKey(lockName, requestId);
        LockHolder holder = activeLocks.get(key);
        if (holder != null) {
            holder.refreshHeartbeat();
            log.debug("Heartbeat refreshed for lock: {}", key);
        }
    }

    @Scheduled(fixedDelayString = "${lock.renew-check-interval-ms:5000}")
    public void autoRenewLocks() {
        if (!lockProperties.isEnableAutoRenew()) {
            return;
        }

        List<String> toRemove = new ArrayList<>();

        activeLocks.forEach((key, lockHolder) -> {
            try {
                if (!lockHolder.canRenew()) {
                    String reason = getRenewDenialReason(lockHolder);
                    log.warn("Lock auto-renewal denied for {}: {}", key, reason);
                    toRemove.add(key);
                    return;
                }

                if (lockHolder.isExpired()) {
                    toRemove.add(key);
                    return;
                }

                long remainingTime = lockHolder.getRemainingTime();
                long threshold = lockHolder.getTimeUnit().toMillis(lockHolder.getLeaseTime()) / 3;

                if (remainingTime < threshold) {
                    boolean renewed = distributedLockService.renewLock(
                            lockHolder.getLockName(),
                            lockHolder.getRequestId(),
                            lockHolder.getLockType(),
                            lockHolder.getLeaseTime(),
                            lockHolder.getTimeUnit()
                    );

                    if (renewed) {
                        lockHolder.incrementRenewCount();
                        long newExpireTime = System.currentTimeMillis() +
                                lockHolder.getTimeUnit().toMillis(lockHolder.getLeaseTime());
                        lockHolder.setExpireTime(newExpireTime);
                        log.info("Auto-renewed lock: {} (renewCount={})", key, lockHolder.getRenewCount());
                    } else {
                        log.warn("Auto-renew failed for lock: {}, removing from registry", key);
                        toRemove.add(key);
                    }
                }
            } catch (Exception e) {
                log.error("Error auto-renewing lock: {}", key, e);
            }
        });

        for (String key : toRemove) {
            LockHolder removed = activeLocks.remove(key);
            if (removed != null) {
                log.warn("Removed lock from renewal registry: {} (held {}ms, renewCount={})",
                        key, System.currentTimeMillis() - removed.getAcquireTime(),
                        removed.getRenewCount());
            }
        }
    }

    @Scheduled(fixedDelayString = "${lock.cleanup-interval-ms:10000}")
    public void cleanupExpiredLocks() {
        List<String> expiredKeys = new ArrayList<>();

        for (Map.Entry<String, LockHolder> entry : activeLocks.entrySet()) {
            if (entry.getValue().isExpired()) {
                expiredKeys.add(entry.getKey());
            }
        }

        for (String key : expiredKeys) {
            LockHolder removed = activeLocks.remove(key);
            if (removed != null) {
                log.warn("Cleaned up expired lock from registry: {} (held {}ms)",
                        key, System.currentTimeMillis() - removed.getAcquireTime());
            }
        }

        if (!expiredKeys.isEmpty()) {
            log.info("Cleaned up {} expired locks from registry", expiredKeys.size());
        }
    }

    private String getRenewDenialReason(LockHolder lockHolder) {
        if (lockHolder.getMaxRenewCount() > 0 && lockHolder.getRenewCount().get() >= lockHolder.getMaxRenewCount()) {
            return "maxRenewCount exceeded (" + lockHolder.getRenewCount() + "/" + lockHolder.getMaxRenewCount() + ")";
        }
        if (lockHolder.getMaxLockDurationMs() > 0) {
            long held = System.currentTimeMillis() - lockHolder.getAcquireTime();
            if (held >= lockHolder.getMaxLockDurationMs()) {
                return "maxLockDuration exceeded (" + held + "ms/" + lockHolder.getMaxLockDurationMs() + "ms)";
            }
        }
        if (lockHolder.getHeartbeatTimeoutMs() > 0) {
            long sinceLastHeartbeat = System.currentTimeMillis() - lockHolder.getLastHeartbeatTime();
            if (sinceLastHeartbeat > lockHolder.getHeartbeatTimeoutMs()) {
                return "heartbeatTimeout exceeded (" + sinceLastHeartbeat + "ms/" + lockHolder.getHeartbeatTimeoutMs() + "ms)";
            }
        }
        return "unknown";
    }

    private String buildKey(String lockName, String requestId) {
        return lockName + ":" + requestId;
    }

    public LockHolder getLockHolder(String lockName, String requestId) {
        return activeLocks.get(buildKey(lockName, requestId));
    }

    public int getActiveLockCount() {
        return activeLocks.size();
    }

    public List<LockHolder> getAllActiveLocks() {
        return new ArrayList<>(activeLocks.values());
    }
}
