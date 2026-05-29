package com.distributed.lock.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Data
@Component
@ConfigurationProperties(prefix = "lock")
public class LockProperties {

    private long defaultWaitTime = 3;

    private long defaultLeaseTime = 30;

    private TimeUnit timeUnit = TimeUnit.SECONDS;

    private boolean enableAutoRenew = true;

    private int renewThreadPoolSize = 10;

    private int maxRenewCount = 10;

    private long maxLockDurationSeconds = 300;

    private long heartbeatTimeoutSeconds = 60;

    private long renewCheckIntervalMs = 5000;

    private long cleanupIntervalMs = 10000;

    private boolean enableDoubleCheck = true;
}
