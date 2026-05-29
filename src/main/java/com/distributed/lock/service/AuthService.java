package com.distributed.lock.service;

import com.distributed.lock.config.AuthProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class AuthService {

    @Autowired
    private AuthProperties authProperties;

    private final Map<String, String> validApiKeys = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        loadApiKeys();
    }

    public void loadApiKeys() {
        validApiKeys.clear();
        if (authProperties.getApiKeys() != null) {
            for (AuthProperties.ApiKeyConfig config : authProperties.getApiKeys()) {
                if (config.isEnabled()) {
                    validApiKeys.put(config.getApiKey(), config.getAppId());
                }
            }
        }
        log.info("Loaded {} valid API keys", validApiKeys.size());
    }

    public boolean validateApiKey(String apiKey) {
        if (!authProperties.isEnabled()) {
            return true;
        }
        if (apiKey == null || apiKey.isEmpty()) {
            return false;
        }
        return validApiKeys.containsKey(apiKey);
    }

    public String getAppIdByApiKey(String apiKey) {
        return validApiKeys.get(apiKey);
    }

    public void addApiKey(String appId, String apiKey) {
        validApiKeys.put(apiKey, appId);
        log.info("Added API key for app: {}", appId);
    }

    public void removeApiKey(String apiKey) {
        String appId = validApiKeys.remove(apiKey);
        if (appId != null) {
            log.info("Removed API key for app: {}", appId);
        }
    }
}
