package com.distributed.lock.service;

import com.distributed.lock.enums.LockType;
import com.distributed.lock.enums.OperationType;
import com.distributed.lock.model.OperationLog;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
public class OperationLogService {

    private static final int MAX_LOG_SIZE = 10000;

    private final ConcurrentLinkedDeque<OperationLog> logQueue = new ConcurrentLinkedDeque<>();

    private final AtomicInteger logCount = new AtomicInteger(0);

    public OperationLog createLog(String appId, String lockName, String requestId,
                                   LockType lockType, OperationType operationType) {
        return OperationLog.builder()
                .id(UUID.randomUUID().toString())
                .appId(appId)
                .lockName(lockName)
                .requestId(requestId)
                .lockType(lockType)
                .operationType(operationType)
                .operationTime(new Date())
                .build();
    }

    public void recordSuccess(OperationLog operationLog, long duration) {
        operationLog.setSuccess(true);
        operationLog.setDuration(duration);
        saveLog(operationLog);
        log.info("Lock operation success - appId: {}, lock: {}, type: {}, request: {}, duration: {}ms",
                operationLog.getAppId(), operationLog.getLockName(),
                operationLog.getOperationType(), operationLog.getRequestId(), duration);
    }

    public void recordFailure(OperationLog operationLog, String errorMessage, long duration) {
        operationLog.setSuccess(false);
        operationLog.setErrorMessage(errorMessage);
        operationLog.setDuration(duration);
        saveLog(operationLog);
        log.error("Lock operation failed - appId: {}, lock: {}, type: {}, request: {}, error: {}",
                operationLog.getAppId(), operationLog.getLockName(),
                operationLog.getOperationType(), operationLog.getRequestId(), errorMessage);
    }

    private void saveLog(OperationLog operationLog) {
        logQueue.offerFirst(operationLog);
        int count = logCount.incrementAndGet();

        if (count > MAX_LOG_SIZE) {
            logQueue.pollLast();
            logCount.decrementAndGet();
        }
    }

    public List<OperationLog> getLogs(String lockName, int limit) {
        List<OperationLog> result = new ArrayList<>();
        int count = 0;

        for (OperationLog log : logQueue) {
            if (lockName == null || lockName.isEmpty() || log.getLockName().equals(lockName)) {
                result.add(log);
                count++;
                if (count >= limit) {
                    break;
                }
            }
        }

        return result;
    }

    public List<OperationLog> getLogsByAppId(String appId, int limit) {
        List<OperationLog> result = new ArrayList<>();
        int count = 0;

        for (OperationLog log : logQueue) {
            if (log.getAppId().equals(appId)) {
                result.add(log);
                count++;
                if (count >= limit) {
                    break;
                }
            }
        }

        return result;
    }

    public int getLogCount() {
        return logCount.get();
    }
}
