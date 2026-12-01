package com.project.backendapi.workspace;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TenantProjectCache {
    private final ConcurrentHashMap<String, List<WorkspaceResponse>> entries = new ConcurrentHashMap<>();

    public List<WorkspaceResponse> get(UUID tenantId) {
        return entries.get("tenant:" + tenantId + ":projects");
    }

    public void put(UUID tenantId, List<WorkspaceResponse> items) {
        entries.put("tenant:" + tenantId + ":projects", List.copyOf(items));
    }

    public void evict(UUID tenantId) {
        entries.remove("tenant:" + tenantId + ":projects");
    }
}
