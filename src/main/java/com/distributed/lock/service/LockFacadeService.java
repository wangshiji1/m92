package com.distributed.lock.service;

import com.distributed.lock.config.LockProperties;
import com.distributed.lock.enums.LockType;
import com.distributed.lock.enums.OperationType;
import com.distributed.lock.model.LockHolder;
import com.distributed.lock.model.OperationLog;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class LockFacadeService {

    @Autowired
    private DistributedLockService distributedLockService;

    @Autowired
    private LockRenewalService lockRenewalService;

    @Autowired
    private OperationLogService operationLogService;

    @Autowired
    private LockProperties lockProperties;

    @Autowired
    private SecurityGuardService securityGuardService;

    @Autowired
    private LockGroupService lockGroupService;

    @Autowired
    private LockContentionService contentionService;

    public boolean acquireLock(String appId, String lockName, String requestId,
                                LockType lockType, Long waitTime, Long leaseTime,
                                boolean autoRenew, String clientIp) {
        long startTime = System.currentTimeMillis();
        OperationLog operationLog = operationLogService.createLog(
                appId, lockName, requestId, lockType, OperationType.ACQUIRE);
        operationLog.setClientIp(clientIp);

        String groupId = lockGroupService.getGroupForLock(lockName);
        if (!lockGroupService.canAccessGroup(appId, groupId)) {
            log.warn("Access denied: appId={} cannot access group={} for lock={}",
                    appId, groupId, lockName);
            operationLogService.recordFailure(operationLog,
                    "Access denied to group: " + groupId, System.currentTimeMillis() - startTime);
            return false;
        }

        try {
            long actualWaitTime = waitTime != null ? waitTime : lockProperties.getDefaultWaitTime();
            long actualLeaseTime = leaseTime != null ? leaseTime : lockProperties.getDefaultLeaseTime();
            TimeUnit timeUnit = lockProperties.getTimeUnit();

            operationLog.setWaitTime(actualWaitTime);
            operationLog.setLeaseTime(actualLeaseTime);

            boolean acquired = distributedLockService.tryLock(
                    lockName, requestId, lockType, actualWaitTime, actualLeaseTime, timeUnit);

            long waitDuration = System.currentTimeMillis() - startTime;
            contentionService.recordAcquireAttempt(lockName, groupId, acquired, waitDuration);

            if (acquired && autoRenew && lockProperties.isEnableAutoRenew()) {
                LockHolder lockHolder = LockHolder.builder()
                        .lockName(lockName)
                        .requestId(requestId)
                        .lockType(lockType)
                        .leaseTime(actualLeaseTime)
                        .timeUnit(timeUnit)
                        .acquireTime(System.currentTimeMillis())
                        .expireTime(System.currentTimeMillis() + timeUnit.toMillis(actualLeaseTime))
                        .autoRenew(true)
                        .maxRenewCount(lockProperties.getMaxRenewCount())
                        .maxLockDurationMs(lockProperties.getMaxLockDurationSeconds() * 1000)
                        .heartbeatTimeoutMs(lockProperties.getHeartbeatTimeoutSeconds() * 1000)
                        .lastHeartbeatTime(System.currentTimeMillis())
                        .build();
                lockRenewalService.registerLock(lockHolder);
            }

            operationLogService.recordSuccess(operationLog, System.currentTimeMillis() - startTime);
            return acquired;
        } catch (Exception e) {
            contentionService.recordAcquireAttempt(lockName, groupId, false,
                    System.currentTimeMillis() - startTime);
            operationLogService.recordFailure(operationLog, e.getMessage(), System.currentTimeMillis() - startTime);
            return false;
        }
    }

    public boolean releaseLock(String appId, String lockName, String requestId,
                                LockType lockType, String clientIp) {
        long startTime = System.currentTimeMillis();
        OperationLog operationLog = operationLogService.createLog(
                appId, lockName, requestId, lockType, OperationType.RELEASE);
        operationLog.setClientIp(clientIp);

        try {
            boolean released = distributedLockService.unlock(lockName, requestId, lockType);
            if (released) {
                lockRenewalService.unregisterLock(lockName, requestId);
            }
            operationLogService.recordSuccess(operationLog, System.currentTimeMillis() - startTime);
            return released;
        } catch (Exception e) {
            operationLogService.recordFailure(operationLog, e.getMessage(), System.currentTimeMillis() - startTime);
            return false;
        }
    }

    public boolean renewLock(String appId, String lockName, String requestId,
                              LockType lockType, Long leaseTime, String clientIp) {
        long startTime = System.currentTimeMillis();
        OperationLog operationLog = operationLogService.createLog(
                appId, lockName, requestId, lockType, OperationType.RENEW);
        operationLog.setClientIp(clientIp);

        try {
            long actualLeaseTime = leaseTime != null ? leaseTime : lockProperties.getDefaultLeaseTime();
            boolean renewed = distributedLockService.renewLock(
                    lockName, requestId, lockType, actualLeaseTime, lockProperties.getTimeUnit());

            if (renewed) {
                LockHolder lockHolder = lockRenewalService.getLockHolder(lockName, requestId);
                if (lockHolder != null) {
                    lockHolder.setExpireTime(System.currentTimeMillis() +
                            lockProperties.getTimeUnit().toMillis(actualLeaseTime));
                    lockHolder.refreshHeartbeat();
                }
            }

            operationLogService.recordSuccess(operationLog, System.currentTimeMillis() - startTime);
            return renewed;
        } catch (Exception e) {
            operationLogService.recordFailure(operationLog, e.getMessage(), System.currentTimeMillis() - startTime);
            return false;
        }
    }

    public boolean forceUnlock(String appId, String lockName, LockType lockType,
                                String clientIp, String operatorRole) {
        long startTime = System.currentTimeMillis();
        OperationLog operationLog = operationLogService.createLog(
                appId, lockName, null, lockType, OperationType.FORCE_UNLOCK);
        operationLog.setClientIp(clientIp);

        if (!securityGuardService.canForceUnlock(lockName, operatorRole, clientIp)) {
            log.warn("Force unlock blocked by security: lock={}, appId={}, ip={}, role={}",
                    lockName, appId, clientIp, operatorRole);
            operationLogService.recordFailure(operationLog,
                    "Force unlock blocked by security policy", System.currentTimeMillis() - startTime);
            return false;
        }

        try {
            boolean unlocked = distributedLockService.forceUnlock(lockName, lockType);
            securityGuardService.recordForceUnlock(lockName, operatorRole, clientIp, unlocked);
            operationLogService.recordSuccess(operationLog, System.currentTimeMillis() - startTime);
            return unlocked;
        } catch (Exception e) {
            operationLogService.recordFailure(operationLog, e.getMessage(), System.currentTimeMillis() - startTime);
            return false;
        }
    }

    public boolean isLocked(String lockName, LockType lockType) {
        return distributedLockService.isLocked(lockName, lockType);
    }

    public boolean isHeldByRequest(String lockName, String requestId, LockType lockType) {
        return distributedLockService.isHeldByRequest(lockName, requestId, lockType);
    }

    public boolean heartbeat(String lockName, String requestId) {
        lockRenewalService.refreshHeartbeat(lockName, requestId);
        return true;
    }

    public boolean isCoreLock(String lockName) {
        return securityGuardService.isCoreLock(lockName);
    }

    public String getLockGroup(String lockName) {
        return lockGroupService.getGroupForLock(lockName);
    }
}
