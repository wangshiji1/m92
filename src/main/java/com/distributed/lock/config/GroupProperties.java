package com.distributed.lock.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Data
@Component
@ConfigurationProperties(prefix = "lock.group")
public class GroupProperties {

    private boolean enableGroupManagement = true;

    private List<GroupConfig> groups = new ArrayList<>();

    @Data
    public static class GroupConfig {
        private String groupId;
        private String groupName;
        private String description;
        private String lockPrefix;
        private boolean enabled = true;
        private List<String> allowedApps = new ArrayList<>();
    }
}
