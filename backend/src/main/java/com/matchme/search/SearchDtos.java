package com.matchme.search;

import com.matchme.photo.IndexStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SearchDtos {

    private SearchDtos() {}

    public record SearchRequest(
            String text,
            boolean useMySelfie,
            UUID clusterId,
            UUID faceId,
            Double minTextScore,
            Double minFaceScore,
            Integer page,
            Integer size
    ) {}

    public record SearchResultItem(
            UUID id,
            UUID tripId,
            String originalFilename,
            String contentType,
            long sizeBytes,
            IndexStatus indexStatus,
            Double textScore,
            Double faceScore,
            double matchScore,
            String thumbnailUrl,
            String fileUrl,
            Instant createdAt
    ) {}

    public record SearchResponse(
            List<SearchResultItem> results,
            int page,
            int size,
            long totalElements,
            String textQuery,
            String faceMode
    ) {}

    public record PersonClusterResponse(
            UUID clusterId,
            long faceCount,
            UUID sampleFaceId,
            UUID samplePhotoId,
            String thumbnailUrl
    ) {}
}
