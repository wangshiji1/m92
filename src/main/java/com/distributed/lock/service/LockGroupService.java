package com.distributed.lock.service;

import com.distributed.lock.config.GroupProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class LockGroupService {

    @Autowired
    private GroupProperties groupProperties;

    @Autowired
    private LockContentionService contentionService;

    private final ConcurrentHashMap<String, GroupProperties.GroupConfig> groupMap = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        loadGroups();
    }

    public void loadGroups() {
        groupMap.clear();
        if (groupProperties.getGroups() != null) {
            for (GroupProperties.GroupConfig config : groupProperties.getGroups()) {
                if (config.isEnabled()) {
                    groupMap.put(config.getGroupId(), config);
                    log.info("Loaded lock group: {} - {}", config.getGroupId(), config.getGroupName());
                }
            }
        }
        log.info("Total loaded lock groups: {}", groupMap.size());
    }

    public String getGroupForLock(String lockName) {
        if (!groupProperties.isEnableGroupManagement()) {
            return "default";
        }

        for (GroupProperties.GroupConfig group : groupMap.values()) {
            if (group.getLockPrefix() != null && lockName.startsWith(group.getLockPrefix())) {
                return group.getGroupId();
            }
        }
        return "default";
    }

    public boolean canAccessGroup(String appId, String groupId) {
        if (!groupProperties.isEnableGroupManagement()) {
            return true;
        }

        GroupProperties.GroupConfig group = groupMap.get(groupId);
        if (group == null) {
            return true;
        }

        if (group.getAllowedApps() == null || group.getAllowedApps().isEmpty()) {
            return true;
        }

        return group.getAllowedApps().contains(appId);
    }

    public GroupProperties.GroupConfig getGroupConfig(String groupId) {
        return groupMap.get(groupId);
    }

    public List<GroupProperties.GroupConfig> getAllGroups() {
        return new ArrayList<>(groupMap.values());
    }

    public Map<String, Object> getGroupSummary(String groupId) {
        GroupProperties.GroupConfig config = groupMap.get(groupId);
        if (config == null) {
            return Collections.emptyMap();
        }

        Map<String, Object> summary = new HashMap<>();
        summary.put("groupId", config.getGroupId());
        summary.put("groupName", config.getGroupName());
        summary.put("description", config.getDescription());
        summary.put("lockPrefix", config.getLockPrefix());
        summary.put("enabled", config.isEnabled());
        summary.put("allowedApps", config.getAllowedApps());

        Map<String, Object> contention = contentionService.getGroupContentionSummary(groupId);
        summary.put("contention", contention);

        return summary;
    }

    public List<Map<String, Object>> getAllGroupSummaries() {
        List<Map<String, Object>> summaries = new ArrayList<>();
        for (String groupId : groupMap.keySet()) {
            summaries.add(getGroupSummary(groupId));
        }
        summaries.sort(Comparator.comparing(m -> (String) m.get("groupId")));
        return summaries;
    }

    public void addGroup(GroupProperties.GroupConfig config) {
        groupMap.put(config.getGroupId(), config);
        log.info("Added lock group: {} - {}", config.getGroupId(), config.getGroupName());
    }

    public void removeGroup(String groupId) {
        groupMap.remove(groupId);
        log.info("Removed lock group: {}", groupId);
    }

    public boolean groupExists(String groupId) {
        return groupMap.containsKey(groupId);
    }
}
