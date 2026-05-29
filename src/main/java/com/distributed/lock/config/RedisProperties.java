package com.distributed.lock.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Data
@Component
@ConfigurationProperties(prefix = "redis")
public class RedisProperties {

    private String mode = "single";

    private SingleConfig single = new SingleConfig();

    private ClusterConfig cluster = new ClusterConfig();

    private PoolConfig pool = new PoolConfig();

    @Data
    public static class SingleConfig {
        private String address = "redis://127.0.0.1:6379";
        private String password;
        private int database = 0;
    }

    @Data
    public static class ClusterConfig {
        private List<String> nodes;
        private String password;
        private int scanInterval = 1000;
        private int retryAttempts = 3;
        private int retryInterval = 1500;
    }

    @Data
    public static class PoolConfig {
        private int minIdle = 5;
        private int maxIdle = 20;
        private int maxActive = 50;
        private int maxWait = 3000;
    }
}
