package com.project.backendapi.task;

import com.project.backendapi.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping({"/api/v1/orgs/{tenantId}", "/api/v1/tenants/{tenantId}"})
public class TaskController {
    private final TaskService service;
    private final CurrentUser currentUser;

    public TaskController(TaskService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    public record CreateTaskBody(@NotBlank @Size(max = 200) String title, @Size(max = 4000) String description) {}

    private String caller() {
        return currentUser.userKey(SecurityContextHolder.getContext().getAuthentication());
    }

    @GetMapping({"/projects/{projectId}/tasks", "/workspaces/{projectId}/tasks"})
    public List<Task> list(@PathVariable UUID tenantId, @PathVariable UUID projectId) {
        return service.listByProject(tenantId, projectId, caller());
    }

    @PostMapping({"/projects/{projectId}/tasks", "/workspaces/{projectId}/tasks"})
    public ResponseEntity<Task> create(@PathVariable UUID tenantId, @PathVariable UUID projectId,
                                       @Valid @RequestBody CreateTaskBody req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(tenantId, projectId, caller(), req.title(), req.description()));
    }

    @GetMapping("/tasks/{taskId}")
    public Task get(@PathVariable UUID tenantId, @PathVariable UUID taskId) {
        return service.get(tenantId, taskId, caller());
    }

    @PatchMapping("/tasks/{taskId}")
    public Task patch(@PathVariable UUID tenantId, @PathVariable UUID taskId, @RequestBody Map<String, Object> body) {
        return service.patch(tenantId, taskId, caller(), body);
    }

    @PutMapping("/tasks/{taskId}")
    public Task put(@PathVariable UUID tenantId, @PathVariable UUID taskId, @RequestBody Map<String, Object> body) {
        return service.patch(tenantId, taskId, caller(), body);
    }

    @DeleteMapping("/tasks/{taskId}")
    public ResponseEntity<Void> delete(@PathVariable UUID tenantId, @PathVariable UUID taskId) {
        service.delete(tenantId, taskId, caller());
        return ResponseEntity.noContent().build();
    }
}
