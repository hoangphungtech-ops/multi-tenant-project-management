package com.project.backendapi.azure;

import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.queue.QueueServiceClient;
import com.azure.storage.queue.QueueServiceClientBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
public class AzureStorageConfig {

    @Bean
    BlobServiceClient blobServiceClient(
            @Value("${app.azure.connection-string:}") String cs,
            @Value("${app.azure.blob-endpoint:}") String blobEndpoint) {
        if (StringUtils.hasText(cs)) {
            return new BlobServiceClientBuilder().connectionString(cs).buildClient();
        }
        if (StringUtils.hasText(blobEndpoint)) {
            return new BlobServiceClientBuilder()
                    .endpoint(blobEndpoint)
                    .credential(new DefaultAzureCredentialBuilder().build())
                    .buildClient();
        }
        return null;
    }

    @Bean
    QueueServiceClient queueServiceClient(
            @Value("${app.azure.connection-string:}") String cs,
            @Value("${app.azure.queue-endpoint:}") String queueEndpoint) {
        if (StringUtils.hasText(cs)) {
            return new QueueServiceClientBuilder().connectionString(cs).buildClient();
        }
        if (StringUtils.hasText(queueEndpoint)) {
            return new QueueServiceClientBuilder()
                    .endpoint(queueEndpoint)
                    .credential(new DefaultAzureCredentialBuilder().build())
                    .buildClient();
        }
        return null;
    }
}
