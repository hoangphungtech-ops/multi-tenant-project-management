package com.project.backendapi.export;

import com.azure.storage.queue.QueueClient;
import com.azure.storage.queue.QueueServiceClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class ExportQueueService {
    private final QueueServiceClient queueServiceClient;
    private final String queueName;
    private final ObjectMapper objectMapper;

    public ExportQueueService(
            @Nullable QueueServiceClient queueServiceClient,
            @Value("${app.azure.queue-name:export-jobs}") String queueName,
            ObjectMapper objectMapper) {
        this.queueServiceClient = queueServiceClient;
        this.queueName = queueName;
        this.objectMapper = objectMapper;
    }

    public String enqueue(UUID jobId, UUID tenantId) {
        if (queueServiceClient == null) {
            return "local-not-sent-" + jobId;
        }
        QueueClient client = queueServiceClient.getQueueClient(queueName);
        try {
            client.createIfNotExists();
        } catch (RuntimeException ignored) {
            // Queue may already be provisioned by Terraform when using least-privilege RBAC.
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("schemaVersion", 1);
        payload.put("jobId", jobId.toString());
        payload.put("claimedTenantId", tenantId.toString());
        String requestId = MDC.get("request_id");
        if (requestId != null && !requestId.isBlank()) {
            payload.put("requestId", requestId);
        }
        try {
            String json = objectMapper.writeValueAsString(payload);
            return client.sendMessage(json).getMessageId();
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize export queue payload", ex);
        }
    }
}
