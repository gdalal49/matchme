package com.matchme.photo;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class PhotoDtos {

    private PhotoDtos() {}

    public record PhotoResponse(
            UUID id,
            UUID tripId,
            String originalFilename,
            String contentType,
            long sizeBytes,
            IndexStatus indexStatus,
            String indexError,
            String thumbnailUrl,
            String fileUrl,
            Instant createdAt
    ) {}

    public record PhotoPageResponse(
            List<PhotoResponse> photos,
            int page,
            int size,
            long totalElements,
            int totalPages,
            Map<String, Long> indexStatusCounts
    ) {}

    public record UploadFailure(
            String filename,
            String reason
    ) {}

    public record UploadBatchResponse(
            List<PhotoResponse> uploaded,
            List<UploadFailure> failed,
            long storageUsedBytes,
            long storageQuotaBytes
    ) {}
}
