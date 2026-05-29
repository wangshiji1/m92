package com.distributed.lock.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Data
@Component
@ConfigurationProperties(prefix = "lock.security")
public class SecurityProperties {

    private boolean enableCoreLockProtection = true;

    private List<String> coreLockPatterns = new ArrayList<>();

    private boolean enableForceUnlockProtection = true;

    private List<String> allowForceUnlockRoles = new ArrayList<>();

    private int maxForceUnlockPerHour = 5;
}
