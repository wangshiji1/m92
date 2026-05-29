package com.distributed.lock.controller;

import com.distributed.lock.dto.LockRequest;
import com.distributed.lock.dto.LockResponse;
import com.distributed.lock.enums.LockType;
import com.distributed.lock.model.LockContentionStats;
import com.distributed.lock.model.LockHolder;
import com.distributed.lock.model.OperationLog;
import com.distributed.lock.service.LockContentionService;
import com.distributed.lock.service.LockFacadeService;
import com.distributed.lock.service.LockGroupService;
import com.distributed.lock.service.LockRenewalService;
import com.distributed.lock.service.OperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/lock")
public class LockController {

    @Autowired
    private LockFacadeService lockFacadeService;

    @Autowired
    private LockRenewalService lockRenewalService;

    @Autowired
    private OperationLogService operationLogService;

    @Autowired
    private LockContentionService contentionService;

    @Autowired
    private LockGroupService lockGroupService;

    @PostMapping("/acquire")
    public LockResponse<Map<String, Object>> acquireLock(
            @Validated @RequestBody LockRequest lockRequest,
            @RequestParam(defaultValue = "true") boolean autoRenew,
            HttpServletRequest request) {
        String appId = (String) request.getAttribute("appId");
        String clientIp = getClientIp(request);

        boolean acquired = lockFacadeService.acquireLock(
                appId,
                lockRequest.getLockName(),
                lockRequest.getRequestId(),
                lockRequest.getLockType(),
                lockRequest.getWaitTime(),
                lockRequest.getLeaseTime(),
                autoRenew,
                clientIp
        );

        Map<String, Object> result = new HashMap<>();
        result.put("acquired", acquired);
        result.put("lockName", lockRequest.getLockName());
        result.put("requestId", lockRequest.getRequestId());
        result.put("groupId", lockFacadeService.getLockGroup(lockRequest.getLockName()));
        result.put("isCoreLock", lockFacadeService.isCoreLock(lockRequest.getLockName()));

        if (acquired) {
            return LockResponse.success(result);
        } else {
            return LockResponse.fail(409, "Failed to acquire lock");
        }
    }

    @PostMapping("/release")
    public LockResponse<Map<String, Object>> releaseLock(
            @Validated @RequestBody LockRequest lockRequest,
            HttpServletRequest request) {
        String appId = (String) request.getAttribute("appId");
        String clientIp = getClientIp(request);

        boolean released = lockFacadeService.releaseLock(
                appId,
                lockRequest.getLockName(),
                lockRequest.getRequestId(),
                lockRequest.getLockType(),
                clientIp
        );

        Map<String, Object> result = new HashMap<>();
        result.put("released", released);
        result.put("lockName", lockRequest.getLockName());
        result.put("requestId", lockRequest.getRequestId());

        if (released) {
            return LockResponse.success(result);
        } else {
            return LockResponse.fail(400, "Failed to release lock - not lock owner or lock not found");
        }
    }

    @PostMapping("/renew")
    public LockResponse<Map<String, Object>> renewLock(
            @Validated @RequestBody LockRequest lockRequest,
            HttpServletRequest request) {
        String appId = (String) request.getAttribute("appId");
        String clientIp = getClientIp(request);

        boolean renewed = lockFacadeService.renewLock(
                appId,
                lockRequest.getLockName(),
                lockRequest.getRequestId(),
                lockRequest.getLockType(),
                lockRequest.getLeaseTime(),
                clientIp
        );

        Map<String, Object> result = new HashMap<>();
        result.put("renewed", renewed);
        result.put("lockName", lockRequest.getLockName());
        result.put("requestId", lockRequest.getRequestId());

        if (renewed) {
            return LockResponse.success(result);
        } else {
            return LockResponse.fail(400, "Failed to renew lock - not lock owner or lock not found");
        }
    }

    @PostMapping("/force-unlock")
    public LockResponse<Map<String, Object>> forceUnlock(
            @RequestParam String lockName,
            @RequestParam(defaultValue = "REENTRANT_LOCK") LockType lockType,
            @RequestParam(defaultValue = "operator") String operatorRole,
            HttpServletRequest request) {
        String appId = (String) request.getAttribute("appId");
        String clientIp = getClientIp(request);

        boolean unlocked = lockFacadeService.forceUnlock(
                appId, lockName, lockType, clientIp, operatorRole);

        Map<String, Object> result = new HashMap<>();
        result.put("unlocked", unlocked);
        result.put("lockName", lockName);
        result.put("isCoreLock", lockFacadeService.isCoreLock(lockName));

        if (unlocked) {
            return LockResponse.success(result);
        } else {
            return LockResponse.fail(403, "Force unlock blocked by security policy");
        }
    }

    @PostMapping("/heartbeat")
    public LockResponse<Map<String, Object>> heartbeat(
            @RequestParam String lockName,
            @RequestParam String requestId,
            HttpServletRequest request) {
        boolean refreshed = lockFacadeService.heartbeat(lockName, requestId);

        Map<String, Object> result = new HashMap<>();
        result.put("heartbeat", refreshed);
        result.put("lockName", lockName);
        result.put("requestId", requestId);

        return LockResponse.success(result);
    }

    @GetMapping("/status")
    public LockResponse<Map<String, Object>> getLockStatus(
            @RequestParam String lockName,
            @RequestParam(required = false) String requestId,
            @RequestParam(defaultValue = "REENTRANT_LOCK") LockType lockType) {
        boolean isLocked = lockFacadeService.isLocked(lockName, lockType);

        Map<String, Object> result = new HashMap<>();
        result.put("lockName", lockName);
        result.put("lockType", lockType);
        result.put("isLocked", isLocked);
        result.put("groupId", lockFacadeService.getLockGroup(lockName));
        result.put("isCoreLock", lockFacadeService.isCoreLock(lockName));

        if (requestId != null && !requestId.isEmpty()) {
            boolean isOwner = lockFacadeService.isHeldByRequest(lockName, requestId, lockType);
            result.put("isOwner", isOwner);
            result.put("requestId", requestId);
        }

        return LockResponse.success(result);
    }

    @GetMapping("/logs")
    public LockResponse<Map<String, Object>> getOperationLogs(
            @RequestParam(required = false) String lockName,
            @RequestParam(defaultValue = "100") int limit,
            HttpServletRequest request) {
        List<OperationLog> logs = operationLogService.getLogs(lockName, limit);

        Map<String, Object> result = new HashMap<>();
        result.put("logs", logs);
        result.put("total", operationLogService.getLogCount());

        return LockResponse.success(result);
    }

    @GetMapping("/stats")
    public LockResponse<Map<String, Object>> getStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("activeLocks", lockRenewalService.getActiveLockCount());
        stats.put("totalOperations", operationLogService.getLogCount());
        stats.putAll(contentionService.getGlobalStats());

        return LockResponse.success(stats);
    }

    @GetMapping("/active-locks")
    public LockResponse<Map<String, Object>> getActiveLocks() {
        List<LockHolder> activeLocks = lockRenewalService.getAllActiveLocks();

        Map<String, Object> result = new HashMap<>();
        result.put("count", activeLocks.size());
        result.put("locks", activeLocks);

        return LockResponse.success(result);
    }

    @GetMapping("/contention/top")
    public LockResponse<Map<String, Object>> getTopContentionLocks(
            @RequestParam(defaultValue = "10") int topN,
            @RequestParam(defaultValue = "contention") String sortBy) {
        List<LockContentionStats> stats;
        if ("waitTime".equalsIgnoreCase(sortBy)) {
            stats = contentionService.getTopWaitTimeLocks(topN);
        } else {
            stats = contentionService.getTopContentionLocks(topN);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("count", stats.size());
        result.put("sortBy", sortBy);
        result.put("locks", stats);

        return LockResponse.success(result);
    }

    @GetMapping("/contention/lock")
    public LockResponse<LockContentionStats> getLockContentionStats(
            @RequestParam String lockName) {
        LockContentionStats stats = contentionService.getLockStats(lockName);
        if (stats == null) {
            return LockResponse.fail(404, "No contention stats for lock: " + lockName);
        }
        return LockResponse.success(stats);
    }

    @PostMapping("/contention/reset")
    public LockResponse<Map<String, Object>> resetContentionStats(
            @RequestParam(required = false) String lockName) {
        if (lockName != null && !lockName.isEmpty()) {
            contentionService.resetStatsForLock(lockName);
        } else {
            contentionService.resetStats();
        }

        Map<String, Object> result = new HashMap<>();
        result.put("reset", true);
        result.put("lockName", lockName != null ? lockName : "all");

        return LockResponse.success(result);
    }

    @GetMapping("/groups")
    public LockResponse<Map<String, Object>> getAllGroups() {
        List<Map<String, Object>> groups = lockGroupService.getAllGroupSummaries();

        Map<String, Object> result = new HashMap<>();
        result.put("count", groups.size());
        result.put("groups", groups);

        return LockResponse.success(result);
    }

    @GetMapping("/group/{groupId}")
    public LockResponse<Map<String, Object>> getGroupDetails(
            @PathVariable String groupId) {
        if (!lockGroupService.groupExists(groupId)) {
            return LockResponse.fail(404, "Group not found: " + groupId);
        }

        Map<String, Object> group = lockGroupService.getGroupSummary(groupId);
        return LockResponse.success(group);
    }

    @GetMapping("/group/{groupId}/contention")
    public LockResponse<Map<String, Object>> getGroupContention(
            @PathVariable String groupId) {
        if (!lockGroupService.groupExists(groupId)) {
            return LockResponse.fail(404, "Group not found: " + groupId);
        }

        List<LockContentionStats> stats = contentionService.getStatsByGroup(groupId);
        Map<String, Object> summary = contentionService.getGroupContentionSummary(groupId);

        Map<String, Object> result = new HashMap<>();
        result.put("groupId", groupId);
        result.put("summary", summary);
        result.put("locks", stats);

        return LockResponse.success(result);
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        return ip.split(",")[0].trim();
    }
}
