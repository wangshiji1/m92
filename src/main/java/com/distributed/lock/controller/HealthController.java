package com.distributed.lock.controller;

import com.distributed.lock.dto.LockResponse;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class HealthController {

    @Autowired
    private RedissonClient redissonClient;

    @GetMapping("/health")
    public LockResponse<Map<String, Object>> health() {
        Map<String, Object> health = new HashMap<>();
        health.put("status", "UP");
        health.put("timestamp", System.currentTimeMillis());

        try {
            health.put("redisConnected", !redissonClient.isShuttingDown());
        } catch (Exception e) {
            health.put("redisConnected", false);
        }

        return LockResponse.success(health);
    }

    @GetMapping("/status")
    public LockResponse<Map<String, Object>> status() {
        Map<String, Object> status = new HashMap<>();
        status.put("service", "distributed-lock-service");
        status.put("version", "1.0.0");
        status.put("status", "running");

        return LockResponse.success(status);
    }
}
