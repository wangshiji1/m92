package com.distributed.lock.service;

import com.distributed.lock.config.LockProperties;
import com.distributed.lock.enums.LockType;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class DistributedLockService {

    @Autowired
    private RedissonClient redissonClient;

    @Autowired
    private LockProperties lockProperties;

    private static final String LOCK_PREFIX = "dlock:";
    private static final String RW_LOCK_PREFIX = "dlock:rw:";

    private static final String LUA_TRY_LOCK =
            "if redis.call('exists', KEYS[1]) == 0 then " +
            "  redis.call('hset', KEYS[1], 'owner', ARGV[1], 'count', '1', 'type', ARGV[2]) " +
            "  redis.call('pexpire', KEYS[1], ARGV[3]) " +
            "  return 1 " +
            "end " +
            "if redis.call('hget', KEYS[1], 'owner') == ARGV[1] then " +
            "  if ARGV[2] == 'REENTRANT_LOCK' then " +
            "    local count = tonumber(redis.call('hget', KEYS[1], 'count')) " +
            "    redis.call('hset', KEYS[1], 'count', tostring(count + 1)) " +
            "    redis.call('pexpire', KEYS[1], ARGV[3]) " +
            "    return 1 " +
            "  end " +
            "  return 0 " +
            "end " +
            "return 0";

    private static final String LUA_UNLOCK =
            "if redis.call('hget', KEYS[1], 'owner') ~= ARGV[1] then " +
            "  return -1 " +
            "end " +
            "local count = tonumber(redis.call('hget', KEYS[1], 'count')) " +
            "if count > 1 then " +
            "  redis.call('hset', KEYS[1], 'count', tostring(count - 1)) " +
            "  return 0 " +
            "end " +
            "redis.call('del', KEYS[1]) " +
            "return 1";

    private static final String LUA_RENEW_LOCK =
            "if redis.call('hget', KEYS[1], 'owner') ~= ARGV[1] then " +
            "  return 0 " +
            "end " +
            "redis.call('pexpire', KEYS[1], ARGV[2]) " +
            "return 1";

    private static final String LUA_FORCE_UNLOCK =
            "redis.call('del', KEYS[1]) " +
            "return 1";

    private static final String LUA_IS_LOCKED =
            "if redis.call('exists', KEYS[1]) == 1 then " +
            "  return 1 " +
            "end " +
            "return 0";

    private static final String LUA_GET_LOCK_OWNER =
            "if redis.call('exists', KEYS[1]) == 0 then " +
            "  return nil " +
            "end " +
            "return redis.call('hget', KEYS[1], 'owner')";

    private static final String LUA_DOUBLE_CHECK =
            "if redis.call('hget', KEYS[1], 'owner') == ARGV[1] then " +
            "  return 1 " +
            "end " +
            "redis.call('del', KEYS[1]) " +
            "return 0";

    public boolean tryLock(String lockName, String requestId, LockType lockType,
                           long waitTime, long leaseTime, TimeUnit timeUnit) {
        String redisKey = buildRedisKey(lockName, lockType);
        long leaseMs = timeUnit.toMillis(leaseTime);
        long waitMs = timeUnit.toMillis(waitTime);

        boolean acquired;
        if (waitMs <= 0) {
            acquired = executeTryLockNoWait(redisKey, requestId, lockType, leaseMs);
        } else {
            acquired = executeTryLockWithWait(redisKey, requestId, lockType, leaseMs, waitMs);
        }

        if (acquired && lockProperties.isEnableDoubleCheck()) {
            acquired = doubleCheckOwnership(redisKey, requestId);
            if (!acquired) {
                log.error("Double-check failed for lock: key={}, owner={}. " +
                        "Possible cross-node sync delay detected!", redisKey, requestId);
            }
        }

        return acquired;
    }

    private boolean doubleCheckOwnership(String redisKey, String requestId) {
        try {
            Long result = redissonClient.getScript().eval(
                    RScript.Mode.READ_WRITE,
                    LUA_DOUBLE_CHECK,
                    RScript.ReturnType.INTEGER,
                    Collections.singletonList(redisKey),
                    requestId
            );
            return result != null && result == 1L;
        } catch (Exception e) {
            log.error("Double-check failed for lock: key={}, owner={}", redisKey, requestId, e);
            return false;
        }
    }

    private boolean executeTryLockNoWait(String redisKey, String requestId,
                                          LockType lockType, long leaseMs) {
        try {
            Long result = redissonClient.getScript().eval(
                    RScript.Mode.READ_WRITE,
                    LUA_TRY_LOCK,
                    RScript.ReturnType.INTEGER,
                    Collections.singletonList(redisKey),
                    requestId,
                    lockType.name(),
                    String.valueOf(leaseMs)
            );

            if (result != null && result == 1L) {
                log.debug("Lock acquired immediately: key={}, owner={}", redisKey, requestId);
                return true;
            }
            return false;
        } catch (Exception e) {
            log.error("Failed to acquire lock: key={}, owner={}", redisKey, requestId, e);
            return false;
        }
    }

    private boolean executeTryLockWithWait(String redisKey, String requestId,
                                            LockType lockType, long leaseMs, long waitMs) {
        long startTime = System.currentTimeMillis();
        try {
            while (true) {
                Long result = redissonClient.getScript().eval(
                        RScript.Mode.READ_WRITE,
                        LUA_TRY_LOCK,
                        RScript.ReturnType.INTEGER,
                        Collections.singletonList(redisKey),
                        requestId,
                        lockType.name(),
                        String.valueOf(leaseMs)
                );

                if (result != null && result == 1L) {
                    log.debug("Lock acquired: key={}, owner={}, waited={}ms",
                            redisKey, requestId, System.currentTimeMillis() - startTime);
                    return true;
                }

                long elapsed = System.currentTimeMillis() - startTime;
                if (elapsed >= waitMs) {
                    log.debug("Lock wait timeout: key={}, owner={}, waited={}ms",
                            redisKey, requestId, elapsed);
                    return false;
                }

                Thread.sleep(Math.min(50, waitMs - elapsed));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.error("Failed to acquire lock with wait: key={}, owner={}", redisKey, requestId, e);
            return false;
        }
    }

    public boolean unlock(String lockName, String requestId, LockType lockType) {
        String redisKey = buildRedisKey(lockName, lockType);
        try {
            Long result = redissonClient.getScript().eval(
                    RScript.Mode.READ_WRITE,
                    LUA_UNLOCK,
                    RScript.ReturnType.INTEGER,
                    Collections.singletonList(redisKey),
                    requestId
            );

            if (result == null) {
                log.warn("Unlock returned null: key={}, owner={}", redisKey, requestId);
                return false;
            }
            if (result == -1L) {
                log.warn("Unlock denied - not lock owner: key={}, owner={}", redisKey, requestId);
                return false;
            }
            if (result == 0L) {
                log.debug("Lock reentry decremented: key={}, owner={}", redisKey, requestId);
                return true;
            }
            log.debug("Lock released: key={}, owner={}", redisKey, requestId);
            return true;
        } catch (Exception e) {
            log.error("Failed to unlock: key={}, owner={}", redisKey, requestId, e);
            return false;
        }
    }

    public boolean forceUnlock(String lockName, LockType lockType) {
        String redisKey = buildRedisKey(lockName, lockType);
        try {
            Long result = redissonClient.getScript().eval(
                    RScript.Mode.READ_WRITE,
                    LUA_FORCE_UNLOCK,
                    RScript.ReturnType.INTEGER,
                    Collections.singletonList(redisKey)
            );
            log.warn("Force unlocked: key={}", redisKey);
            return result != null && result == 1L;
        } catch (Exception e) {
            log.error("Failed to force unlock: key={}", redisKey, e);
            return false;
        }
    }

    public boolean renewLock(String lockName, String requestId, LockType lockType,
                             long leaseTime, TimeUnit timeUnit) {
        String redisKey = buildRedisKey(lockName, lockType);
        long leaseMs = timeUnit.toMillis(leaseTime);
        try {
            Long result = redissonClient.getScript().eval(
                    RScript.Mode.READ_WRITE,
                    LUA_RENEW_LOCK,
                    RScript.ReturnType.INTEGER,
                    Collections.singletonList(redisKey),
                    requestId,
                    String.valueOf(leaseMs)
            );

            if (result != null && result == 1L) {
                log.debug("Lock renewed: key={}, owner={}, lease={}ms", redisKey, requestId, leaseMs);
                return true;
            }
            log.warn("Lock renew denied - not lock owner: key={}, owner={}", redisKey, requestId);
            return false;
        } catch (Exception e) {
            log.error("Failed to renew lock: key={}, owner={}", redisKey, requestId, e);
            return false;
        }
    }

    public boolean isLocked(String lockName, LockType lockType) {
        String redisKey = buildRedisKey(lockName, lockType);
        try {
            Long result = redissonClient.getScript().eval(
                    RScript.Mode.READ_ONLY,
                    LUA_IS_LOCKED,
                    RScript.ReturnType.INTEGER,
                    Collections.singletonList(redisKey)
            );
            return result != null && result == 1L;
        } catch (Exception e) {
            log.error("Failed to check lock status: key={}", redisKey, e);
            return false;
        }
    }

    public boolean isHeldByRequest(String lockName, String requestId, LockType lockType) {
        String redisKey = buildRedisKey(lockName, lockType);
        try {
            String owner = redissonClient.getScript().eval(
                    RScript.Mode.READ_ONLY,
                    LUA_GET_LOCK_OWNER,
                    RScript.ReturnType.VALUE,
                    Collections.singletonList(redisKey)
            );
            return requestId.equals(owner);
        } catch (Exception e) {
            log.error("Failed to check lock owner: key={}, owner={}", redisKey, requestId, e);
            return false;
        }
    }

    private String buildRedisKey(String lockName, LockType lockType) {
        if (lockType == LockType.EXCLUSIVE_LOCK) {
            return RW_LOCK_PREFIX + lockName;
        }
        return LOCK_PREFIX + lockName;
    }
}
