package com.distributed.lock.service;

import com.distributed.lock.config.SecurityProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

@Slf4j
@Service
public class SecurityGuardService {

    @Autowired
    private SecurityProperties securityProperties;

    private final ConcurrentHashMap<String, Pattern> coreLockPatterns = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, AtomicInteger> forceUnlockCounter = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        loadCoreLockPatterns();
    }

    public void loadCoreLockPatterns() {
        coreLockPatterns.clear();
        if (securityProperties.getCoreLockPatterns() != null) {
            for (String pattern : securityProperties.getCoreLockPatterns()) {
                coreLockPatterns.put(pattern, Pattern.compile(convertToRegex(pattern)));
            }
        }
        log.info("Loaded {} core lock protection patterns", coreLockPatterns.size());
    }

    private String convertToRegex(String pattern) {
        return pattern
                .replace(".", "\\.")
                .replace("*", ".*")
                .replace("?", ".");
    }

    public boolean isCoreLock(String lockName) {
        if (!securityProperties.isEnableCoreLockProtection()) {
            return false;
        }
        for (Pattern pattern : coreLockPatterns.values()) {
            if (pattern.matcher(lockName).matches()) {
                return true;
            }
        }
        return false;
    }

    public boolean canForceUnlock(String lockName, String operatorRole, String operatorIp) {
        if (!securityProperties.isEnableForceUnlockProtection()) {
            return true;
        }

        if (isCoreLock(lockName)) {
            if (securityProperties.getAllowForceUnlockRoles() != null
                    && !securityProperties.getAllowForceUnlockRoles().contains(operatorRole)) {
                log.warn("Force unlock denied for core lock: {}, operatorRole: {}, operatorIp: {}",
                        lockName, operatorRole, operatorIp);
                return false;
            }
        }

        String hourKey = operatorIp + ":" + System.currentTimeMillis() / 3600000;
        AtomicInteger count = forceUnlockCounter.computeIfAbsent(hourKey, k -> new AtomicInteger(0));

        if (count.incrementAndGet() > securityProperties.getMaxForceUnlockPerHour()) {
            log.warn("Force unlock rate limit exceeded for IP: {}, count: {}",
                    operatorIp, count.get());
            return false;
        }

        return true;
    }

    public void recordForceUnlock(String lockName, String operatorRole, String operatorIp, boolean success) {
        if (success) {
            log.warn("FORCE_UNLOCK executed: lock={}, operatorRole={}, operatorIp={}",
                    lockName, operatorRole, operatorIp);
        }
    }
}
