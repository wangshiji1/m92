package com.distributed.lock;

import com.distributed.lock.config.AuthProperties;
import com.distributed.lock.config.GroupProperties;
import com.distributed.lock.config.LockProperties;
import com.distributed.lock.config.RedisProperties;
import com.distributed.lock.config.SecurityProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({
        LockProperties.class,
        RedisProperties.class,
        AuthProperties.class,
        SecurityProperties.class,
        GroupProperties.class
})
public class DistributedLockApplication {
    public static void main(String[] args) {
        SpringApplication.run(DistributedLockApplication.class, args);
    }
}
