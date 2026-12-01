package com.project.backendapi.azure;

import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.models.UserDelegationKey;
import com.azure.storage.blob.sas.BlobSasPermission;
import com.azure.storage.blob.sas.BlobServiceSasSignatureValues;
import com.azure.storage.common.sas.SasProtocol;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;

@Service
public class BlobSasService {
    private final BlobServiceClient blobService;
    private final String containerName;
    private final boolean useDelegationSas;

    public BlobSasService(
            @Nullable BlobServiceClient blobService,
            @Value("${app.azure.blob-container:exports}") String containerName,
            @Value("${app.azure.connection-string:}") String cs,
            @Value("${app.azure.blob-endpoint:}") String blobEndpoint) {
        this.blobService = blobService;
        this.containerName = containerName;
        this.useDelegationSas = !StringUtils.hasText(cs) && StringUtils.hasText(blobEndpoint);
    }

    public String createReadSas(String blobName) {
        if (blobService == null) {
            throw new IllegalStateException("Azure Storage is not configured");
        }
        var container = blobService.getBlobContainerClient(containerName);
        if (!useDelegationSas) {
            container.createIfNotExists();
        }
        var blob = container.getBlobClient(blobName);
        OffsetDateTime startsOn = OffsetDateTime.now().minusMinutes(5);
        OffsetDateTime expiresOn = OffsetDateTime.now().plusMinutes(10);
        BlobSasPermission permission = new BlobSasPermission().setReadPermission(true);

        if (useDelegationSas) {
            UserDelegationKey delegationKey = blobService.getUserDelegationKey(startsOn, expiresOn);
            BlobServiceSasSignatureValues values = new BlobServiceSasSignatureValues(expiresOn, permission)
                    .setStartTime(startsOn)
                    .setProtocol(SasProtocol.HTTPS_ONLY);
            return blob.getBlobUrl() + "?" + blob.generateUserDelegationSas(values, delegationKey);
        }

        BlobServiceSasSignatureValues values = new BlobServiceSasSignatureValues(expiresOn, permission)
                .setProtocol(SasProtocol.HTTPS_HTTP);
        return blob.getBlobUrl() + "?" + blob.generateSas(values);
    }
}
