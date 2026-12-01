package com.cloudsaas.tv3.worker;

import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Configuration
@Profile("worker & azure")
class AzureExportConfiguration {
    private static final Logger log = LoggerFactory.getLogger(AzureExportConfiguration.class);

    @Bean
    ExportMessageProcessor azureExportMessageProcessor(
            @Value("${SPRING_DATASOURCE_URL:}") String jdbcUrl,
            @Value("${SPRING_DATASOURCE_USERNAME:}") String username,
            @Value("${SPRING_DATASOURCE_PASSWORD:}") String password,
            @Value("${AZURE_STORAGE_BLOB_ENDPOINT:}") String blobEndpoint,
            @Value("${AZURE_STORAGE_CONTAINER_EXPORTS:exports}") String containerName,
            @Value("${APPLICATIONINSIGHTS_CONNECTION_STRING:}") String appInsightsConn,
            MeterRegistry metrics) {
        if (jdbcUrl.isBlank() || username.isBlank() || password.isBlank()) {
            throw new IllegalStateException("PostgreSQL datasource env vars are required for worker & azure profile");
        }
        if (blobEndpoint.isBlank()) {
            throw new IllegalStateException("AZURE_STORAGE_BLOB_ENDPOINT is required for worker & azure profile");
        }

        BlobContainerClient container = new BlobServiceClientBuilder()
                .endpoint(blobEndpoint)
                .credential(new DefaultAzureCredentialBuilder().build())
                .buildClient()
                .getBlobContainerClient(containerName);

        var delegate = new LocalWorkspaceExportProcessor(
                jdbcUrl, username, password, container, metrics.counter("worker_tenant_mismatch_total"));
        var reporter = AppInsightsMetricReporter.fromConnectionString(appInsightsConn);

        return message -> {
            MessageProcessingDecision decision = delegate.process(message);
            if (decision == MessageProcessingDecision.POISON_TENANT_MISMATCH) {
                reporter.trackCountMetric("worker_tenant_mismatch_total", 1.0);
            }
            return decision;
        };
    }

    static final class AppInsightsMetricReporter {
        private static final Pattern IKEY_PATTERN = Pattern.compile("InstrumentationKey=([^;]+)", Pattern.CASE_INSENSITIVE);
        private static final Pattern ENDPOINT_PATTERN = Pattern.compile("IngestionEndpoint=([^;]+)", Pattern.CASE_INSENSITIVE);

        private final String instrumentationKey;
        private final String trackUrl;
        private final HttpClient http;

        private AppInsightsMetricReporter(String instrumentationKey, String ingestionEndpoint) {
            this.instrumentationKey = instrumentationKey;
            this.trackUrl = ingestionEndpoint.replaceAll("/+$", "") + "/v2/track";
            this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        }

        static AppInsightsMetricReporter fromConnectionString(String conn) {
            if (conn == null || conn.isBlank()) {
                return new AppInsightsMetricReporter("", "");
            }
            Matcher ik = IKEY_PATTERN.matcher(conn);
            Matcher ep = ENDPOINT_PATTERN.matcher(conn);
            String key = ik.find() ? ik.group(1).trim() : "";
            String url = ep.find() ? ep.group(1).trim() : "https://dc.services.visualstudio.com";
            return new AppInsightsMetricReporter(key, url);
        }

        void trackCountMetric(String metricName, double value) {
            if (instrumentationKey.isBlank()) {
                return;
            }
            try {
                String body = """
                        [{"name":"Microsoft.ApplicationInsights.Metric","time":"%s","iKey":"%s","data":{"baseType":"MetricData","baseData":{"ver":2,"metrics":[{"name":"%s","kind":0,"value":%s,"count":1}]}}}]
                        """.formatted(Instant.now().toString(), instrumentationKey, metricName, value);
                HttpRequest req = HttpRequest.newBuilder(URI.create(trackUrl))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
                log.atInfo().addKeyValue("metric", metricName).addKeyValue("ingestStatus", resp.statusCode())
                        .log("appinsights_custom_metric_sent metric={} status={}", metricName, resp.statusCode());
            } catch (Exception ex) {
                log.warn("appinsights_custom_metric_failed type={}", ex.getClass().getSimpleName());
            }
        }
    }
}
