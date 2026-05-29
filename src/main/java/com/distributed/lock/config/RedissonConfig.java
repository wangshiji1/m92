package com.distributed.lock.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.config.ReadMode;
import org.redisson.config.SubscriptionMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RedissonConfig {

    @Autowired
    private RedisProperties redisProperties;

    @Bean
    public RedissonClient redissonClient() {
        Config config = new Config();
        String mode = redisProperties.getMode();

        if ("cluster".equalsIgnoreCase(mode)) {
            configureCluster(config);
        } else {
            configureSingle(config);
        }

        return Redisson.create(config);
    }

    private void configureSingle(Config config) {
        RedisProperties.SingleConfig singleConfig = redisProperties.getSingle();
        RedisProperties.PoolConfig poolConfig = redisProperties.getPool();

        config.useSingleServer()
                .setAddress(singleConfig.getAddress())
                .setPassword(singleConfig.getPassword())
                .setDatabase(singleConfig.getDatabase())
                .setConnectionMinimumIdleSize(poolConfig.getMinIdle())
                .setConnectionPoolSize(poolConfig.getMaxActive())
                .setConnectTimeout(poolConfig.getMaxWait())
                .setIdleConnectionTimeout(10000)
                .setTimeout(3000)
                .setRetryAttempts(3)
                .setRetryInterval(1500);
    }

    private void configureCluster(Config config) {
        RedisProperties.ClusterConfig clusterConfig = redisProperties.getCluster();
        RedisProperties.PoolConfig poolConfig = redisProperties.getPool();

        config.useClusterServers()
                .addNodeAddress(clusterConfig.getNodes().toArray(new String[0]))
                .setPassword(clusterConfig.getPassword())
                .setScanInterval(clusterConfig.getScanInterval())
                .setRetryAttempts(clusterConfig.getRetryAttempts())
                .setRetryInterval(clusterConfig.getRetryInterval())
                .setReadMode(ReadMode.MASTER)
                .setSubscriptionMode(SubscriptionMode.MASTER)
                .setMasterConnectionMinimumIdleSize(poolConfig.getMinIdle())
                .setMasterConnectionPoolSize(poolConfig.getMaxActive())
                .setSlaveConnectionMinimumIdleSize(poolConfig.getMinIdle())
                .setSlaveConnectionPoolSize(poolConfig.getMaxActive())
                .setConnectTimeout(poolConfig.getMaxWait())
                .setIdleConnectionTimeout(10000)
                .setTimeout(3000);
    }
}
