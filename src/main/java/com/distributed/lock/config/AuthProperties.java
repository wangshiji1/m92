package com.distributed.lock.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Data
@Component
@ConfigurationProperties(prefix = "auth")
public class AuthProperties {

    private boolean enabled = true;

    private List<ApiKeyConfig> apiKeys;

    @Data
    public static class ApiKeyConfig {
        private String appId;
        private String apiKey;
        private boolean enabled = true;
    }
}
