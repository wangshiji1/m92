package com.distributed.lock.service;

import com.distributed.lock.model.LockContentionStats;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
public class LockContentionService {

    private final ConcurrentHashMap<String, LockContentionStats> statsMap = new ConcurrentHashMap<>();

    private static final int MAX_STATS_SIZE = 10000;

    @PostConstruct
    public void init() {
        log.info("Lock contention stats service initialized");
    }

    public void recordAcquireAttempt(String lockName, String groupId, boolean success, long waitTimeMs) {
        LockContentionStats stats = statsMap.computeIfAbsent(lockName, k ->
                LockContentionStats.builder()
                        .lockName(lockName)
                        .groupId(groupId)
                        .build()
        );
        stats.recordAcquire(success, waitTimeMs);

        if (statsMap.size() > MAX_STATS_SIZE) {
            cleanupOldStats();
        }
    }

    public LockContentionStats getLockStats(String lockName) {
        return statsMap.get(lockName);
    }

    public List<LockContentionStats> getTopContentionLocks(int topN) {
        return statsMap.values().stream()
                .sorted(Comparator.comparingDouble(LockContentionStats::getContentionRate).reversed())
                .limit(topN)
                .collect(Collectors.toList());
    }

    public List<LockContentionStats> getTopWaitTimeLocks(int topN) {
        return statsMap.values().stream()
                .sorted(Comparator.comparingDouble(LockContentionStats::getAvgWaitTimeMs).reversed())
                .limit(topN)
                .collect(Collectors.toList());
    }

    public List<LockContentionStats> getStatsByGroup(String groupId) {
        return statsMap.values().stream()
                .filter(stats -> groupId.equals(stats.getGroupId()))
                .collect(Collectors.toList());
    }

    public Map<String, Object> getGroupContentionSummary(String groupId) {
        List<LockContentionStats> groupStats = getStatsByGroup(groupId);

        long totalAttempts = groupStats.stream()
                .mapToLong(s -> s.getTotalAcquireAttempts().get())
                .sum();
        long totalFailures = groupStats.stream()
                .mapToLong(s -> s.getFailedAcquires().get())
                .sum();
        double avgContentionRate = totalAttempts > 0
                ? (double) totalFailures / totalAttempts * 100
                : 0;

        Map<String, Object> summary = new HashMap<>();
        summary.put("groupId", groupId);
        summary.put("totalLocks", groupStats.size());
        summary.put("totalAcquireAttempts", totalAttempts);
        summary.put("totalFailedAcquires", totalFailures);
        summary.put("avgContentionRate", String.format("%.2f%%", avgContentionRate));

        return summary;
    }

    public Map<String, Object> getGlobalStats() {
        Collection<LockContentionStats> allStats = statsMap.values();

        long totalAttempts = allStats.stream()
                .mapToLong(s -> s.getTotalAcquireAttempts().get())
                .sum();
        long totalSuccess = allStats.stream()
                .mapToLong(s -> s.getSuccessfulAcquires().get())
                .sum();
        long totalFailures = allStats.stream()
                .mapToLong(s -> s.getFailedAcquires().get())
                .sum();
        double avgContentionRate = totalAttempts > 0
                ? (double) totalFailures / totalAttempts * 100
                : 0;

        Map<String, Object> stats = new HashMap<>();
        stats.put("totalLocksTracked", statsMap.size());
        stats.put("totalAcquireAttempts", totalAttempts);
        stats.put("successfulAcquires", totalSuccess);
        stats.put("failedAcquires", totalFailures);
        stats.put("avgContentionRate", String.format("%.2f%%", avgContentionRate));

        return stats;
    }

    private void cleanupOldStats() {
        long cutoffTime = System.currentTimeMillis() - 3600000;
        statsMap.entrySet().removeIf(entry ->
                entry.getValue().getLastAcquireTime() < cutoffTime
        );
        log.info("Cleaned up old lock stats, remaining: {}", statsMap.size());
    }

    public void resetStats() {
        statsMap.clear();
        log.info("All lock contention stats reset");
    }

    public void resetStatsForLock(String lockName) {
        statsMap.remove(lockName);
        log.info("Stats reset for lock: {}", lockName);
    }
}
