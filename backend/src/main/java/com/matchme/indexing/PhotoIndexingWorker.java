package com.matchme.indexing;

import com.matchme.common.config.AppProperties;
import com.matchme.photo.IndexStatus;
import com.matchme.photo.PhotoEntity;
import com.matchme.photo.PhotoRepository;
import com.matchme.storage.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Background worker that extracts OpenCLIP and InsightFace embeddings for an uploaded photo
 * and saves them into PostgreSQL + {@code pgvector}.
 *
 * <p>Slow HTTP calls to the AI container run <b>outside</b> database transactions so Postgres
 * connections are never held idle while models run inference.
 */
@Service
public class PhotoIndexingWorker {

    private static final Logger log = LoggerFactory.getLogger(PhotoIndexingWorker.class);

    private final PhotoRepository photoRepository;
    private final FaceRepository faceRepository;
    private final StorageService storageService;
    private final AiServiceClient aiServiceClient;
    private final FaceCropService faceCropService;
    private final FaceClusteringService faceClusteringService;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final int clipDimension;
    private final int faceDimension;

    public PhotoIndexingWorker(
            PhotoRepository photoRepository,
            FaceRepository faceRepository,
            StorageService storageService,
            AiServiceClient aiServiceClient,
            FaceCropService faceCropService,
            FaceClusteringService faceClusteringService,
            JdbcTemplate jdbcTemplate,
            TransactionTemplate transactionTemplate,
            AppProperties properties
    ) {
        this.photoRepository = photoRepository;
        this.faceRepository = faceRepository;
        this.storageService = storageService;
        this.aiServiceClient = aiServiceClient;
        this.faceCropService = faceCropService;
        this.faceClusteringService = faceClusteringService;
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
        this.clipDimension = properties.ai().clipDimension();
        this.faceDimension = properties.ai().faceDimension();
    }

    @Async("indexingExecutor")
    public void indexPhotoAsync(UUID photoId) {
        indexPhoto(photoId);
    }

    public void indexPhoto(UUID photoId) {
        PhotoEntity photo = photoRepository.findById(photoId).orElse(null);
        if (photo == null) {
            return;
        }

        // Immediately commit PROCESSING so polling clients see live indexing progress.
        updateStatus(photoId, IndexStatus.PROCESSING, null);

        try {
            byte[] imageBytes = readPhotoBytes(photo.getStorageKey());

            // Slow AI inference calls happen outside any DB transaction.
            float[] clipVec = aiServiceClient.embedImage(imageBytes, photo.getOriginalFilename());
            String clipLiteral = PgVectorSupport.toLiteral(clipVec, clipDimension);

            List<AiServiceClient.DetectedFace> detectedFaces =
                    aiServiceClient.detectFaces(imageBytes, photo.getOriginalFilename());

            List<PreparedFace> preparedFaces = detectedFaces.stream()
                    .map(face -> prepareFace(photo.getTripId(), imageBytes, face))
                    .toList();

            List<String> oldThumbKeys = transactionTemplate.execute(status -> {
                jdbcTemplate.update(
                        "UPDATE photos SET clip_embedding = CAST(? AS vector) WHERE id = ?",
                        clipLiteral,
                        photoId
                );

                List<String> staleThumbs = faceRepository.findAllByPhotoId(photoId).stream()
                        .map(FaceEntity::getThumbKey)
                        .toList();
                faceRepository.deleteAllByPhotoId(photoId);

                for (PreparedFace pf : preparedFaces) {
                    UUID clusterId = faceClusteringService.assignCluster(photo.getTripId(), pf.vectorLiteral());
                    jdbcTemplate.update(
                            """
                            INSERT INTO faces (id, photo_id, trip_id, bbox_x, bbox_y, bbox_w, bbox_h, thumb_key, cluster_id, embedding)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS vector))
                            """,
                            pf.faceId(),
                            photoId,
                            photo.getTripId(),
                            pf.bboxX(),
                            pf.bboxY(),
                            pf.bboxW(),
                            pf.bboxH(),
                            pf.thumbKey(),
                            clusterId,
                            pf.vectorLiteral()
                    );
                }

                updateStatus(photoId, IndexStatus.READY, null);
                return staleThumbs;
            });

            if (oldThumbKeys != null) {
                for (String staleKey : oldThumbKeys) {
                    deleteQuietly(staleKey);
                }
            }
            log.info("Indexed photo {} ({} faces detected)", photoId, preparedFaces.size());
        } catch (RuntimeException ex) {
            log.error("Failed to index photo {}: {}", photoId, ex.getMessage());
            updateStatus(photoId, IndexStatus.FAILED, truncate(ex.getMessage(), 500));
        }
    }

    private PreparedFace prepareFace(UUID tripId, byte[] imageBytes, AiServiceClient.DetectedFace face) {
        UUID faceId = UUID.randomUUID();
        String vectorLiteral = PgVectorSupport.toLiteral(face.embedding(), faceDimension);
        String faceThumbKey = "trips/" + tripId + "/faces/" + faceId + ".jpg";
        try {
            byte[] cropBytes = faceCropService.cropFaceThumbnail(
                    imageBytes, face.bboxX(), face.bboxY(), face.bboxW(), face.bboxH()
            );
            storageService.saveBytes(faceThumbKey, cropBytes);
        } catch (RuntimeException ex) {
            log.warn("Face crop skipped for face {}: {}", faceId, ex.getMessage());
            faceThumbKey = null;
        }
        return new PreparedFace(
                faceId,
                face.bboxX(),
                face.bboxY(),
                face.bboxW(),
                face.bboxH(),
                faceThumbKey,
                vectorLiteral
        );
    }

    private void updateStatus(UUID photoId, IndexStatus status, String error) {
        photoRepository.findById(photoId).ifPresent(entity -> {
            entity.setIndexStatus(status);
            entity.setIndexError(error);
            photoRepository.save(entity);
        });
    }

    private byte[] readPhotoBytes(String storageKey) {
        try {
            return storageService.loadAsResource(storageKey).getContentAsByteArray();
        } catch (IOException ex) {
            throw new AiServiceException("Failed to read stored photo bytes for indexing", ex);
        }
    }

    private void deleteQuietly(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            storageService.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Failed to delete old face thumbnail {}", key, ex);
        }
    }

    private String truncate(String text, int maxLen) {
        if (text == null || text.isBlank()) {
            return "Indexing error";
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen);
    }

    private record PreparedFace(
            UUID faceId,
            float bboxX,
            float bboxY,
            float bboxW,
            float bboxH,
            String thumbKey,
            String vectorLiteral
    ) {}
}
