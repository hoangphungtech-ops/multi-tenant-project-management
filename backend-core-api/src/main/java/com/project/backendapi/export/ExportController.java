package com.project.backendapi.export;

import com.project.backendapi.security.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/tenants/{tenantId}/exports", "/api/v1/orgs/{tenantId}/exports"})
public class ExportController {
    private final ExportService service;
    private final CurrentUser currentUser;

    public ExportController(ExportService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    public record CreateExportBody(UUID projectId) {}

    private String caller() {
        return currentUser.userKey(SecurityContextHolder.getContext().getAuthentication());
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(
            @PathVariable UUID tenantId,
            @RequestBody(required = false) CreateExportBody body) {
        UUID projectId = body != null ? body.projectId() : null;
        return ResponseEntity.accepted().body(service.create(tenantId, projectId, caller()));
    }

    @GetMapping
    public List<Map<String, Object>> list(@PathVariable UUID tenantId) {
        return service.list(tenantId, caller());
    }

    @GetMapping("/{jobId}")
    public Map<String, Object> get(@PathVariable UUID tenantId, @PathVariable UUID jobId) {
        return service.get(tenantId, jobId, caller());
    }

    @GetMapping("/{jobId}/download")
    public Map<String, Object> download(@PathVariable UUID tenantId, @PathVariable UUID jobId) {
        return service.download(tenantId, jobId, caller());
    }
}
