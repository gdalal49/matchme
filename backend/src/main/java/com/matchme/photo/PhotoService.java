package com.matchme.photo;

import com.matchme.auth.UserEntity;
import com.matchme.auth.UserRepository;
import com.matchme.common.config.AppProperties;
import com.matchme.indexing.FaceEntity;
import com.matchme.indexing.FaceRepository;
import com.matchme.indexing.PhotoIndexingWorker;
import com.matchme.photo.PhotoDtos.PhotoPageResponse;
import com.matchme.photo.PhotoDtos.PhotoResponse;
import com.matchme.photo.PhotoDtos.UploadBatchResponse;
import com.matchme.photo.PhotoDtos.UploadFailure;
import com.matchme.storage.StorageService;
import com.matchme.trip.TripEntity;
import com.matchme.trip.TripRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PhotoService {

    private static final Logger log = LoggerFactory.getLogger(PhotoService.class);

    private final PhotoRepository photoRepository;
    private final FaceRepository faceRepository;
    private final TripRepository tripRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final ImageValidationService imageValidationService;
    private final ThumbnailService thumbnailService;
    private final PhotoIndexingWorker photoIndexingWorker;
    private final long quotaBytes;

    public PhotoService(
            PhotoRepository photoRepository,
            FaceRepository faceRepository,
            TripRepository tripRepository,
            UserRepository userRepository,
            StorageService storageService,
            ImageValidationService imageValidationService,
            ThumbnailService thumbnailService,
            PhotoIndexingWorker photoIndexingWorker,
            AppProperties properties
    ) {
        this.photoRepository = photoRepository;
        this.faceRepository = faceRepository;
        this.tripRepository = tripRepository;
        this.userRepository = userRepository;
        this.storageService = storageService;
        this.imageValidationService = imageValidationService;
        this.thumbnailService = thumbnailService;
        this.photoIndexingWorker = photoIndexingWorker;
        this.quotaBytes = properties.storage().userQuotaBytes();
    }

    /**
     * Uploads one or more photos into a trip while enforcing the per-user quota atomically.
     * Schedules async AI indexing strictly <b>after</b> transaction commit so workers never see uncommitted rows.
     */
    @Transactional
    public UploadBatchResponse uploadPhotos(UUID userId, UUID tripId, List<MultipartFile> files) {
        requireOwnedTrip(tripId, userId);

        if (files == null || files.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one image file is required");
        }

        List<PhotoResponse> uploaded = new ArrayList<>();
        List<UploadFailure> failed = new ArrayList<>();
        List<UUID> toIndex = new ArrayList<>();

        for (MultipartFile file : files) {
            String fallbackName = file != null && file.getOriginalFilename() != null
                    ? file.getOriginalFilename()
                    : "unknown";
            try {
                PhotoEntity saved = uploadSingle(userId, tripId, file);
                uploaded.add(toResponse(saved, "/api/trips/" + tripId + "/photos/" + saved.getId() + "/file"));
                toIndex.add(saved.getId());
            } catch (ResponseStatusException ex) {
                failed.add(new UploadFailure(fallbackName, ex.getReason() != null ? ex.getReason() : "Upload rejected"));
            }
        }

        if (uploaded.isEmpty() && !failed.isEmpty()) {
            boolean quotaError = failed.stream().anyMatch(f -> f.reason().toLowerCase().contains("quota"));
            HttpStatus status = quotaError ? HttpStatus.PAYLOAD_TOO_LARGE : HttpStatus.BAD_REQUEST;
            throw new ResponseStatusException(status, failed.getFirst().reason());
        }

        scheduleIndexingAfterCommit(toIndex);

        long used = userRepository.findById(userId)
                .map(UserEntity::getStorageUsedBytes)
                .orElse(0L);
        return new UploadBatchResponse(uploaded, failed, used, quotaBytes);
    }

    @Transactional
    public int reindexPendingOrFailed(UUID userId, UUID tripId) {
        requireOwnedTrip(tripId, userId);
        List<UUID> ids = photoRepository.findAllByTripId(tripId).stream()
                .filter(p -> p.getIndexStatus() == IndexStatus.PENDING || p.getIndexStatus() == IndexStatus.FAILED)
                .map(PhotoEntity::getId)
                .toList();
        scheduleIndexingAfterCommit(ids);
        return ids.size();
    }

    @Transactional
    public void reindexSingle(UUID userId, UUID tripId, UUID photoId) {
        requireOwnedTrip(tripId, userId);
        PhotoEntity photo = photoRepository.findByIdAndTripId(photoId, tripId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));
        photo.setIndexStatus(IndexStatus.PENDING);
        photo.setIndexError(null);
        photoRepository.save(photo);
        scheduleIndexingAfterCommit(List.of(photoId));
    }

    @Transactional(readOnly = true)
    public PhotoPageResponse listOwnerPhotos(UUID userId, UUID tripId, Pageable pageable) {
        requireOwnedTrip(tripId, userId);
        return buildPageResponse(tripId, pageable, "/api/trips/" + tripId + "/photos/");
    }

    @Transactional(readOnly = true)
    public PhotoPageResponse listSharedPhotos(String token, Pageable pageable) {
        TripEntity trip = requireSharedTrip(token);
        return buildPageResponse(trip.getId(), pageable, "/api/shared/" + token + "/photos/");
    }

    @Transactional(readOnly = true)
    public LoadedPhoto loadOwnerPhotoFile(UUID userId, UUID tripId, UUID photoId, boolean thumb) {
        requireOwnedTrip(tripId, userId);
        return loadPhotoFileInternal(tripId, photoId, thumb);
    }

    @Transactional(readOnly = true)
    public LoadedPhoto loadSharedPhotoFile(String token, UUID photoId, boolean thumb) {
        TripEntity trip = requireSharedTrip(token);
        return loadPhotoFileInternal(trip.getId(), photoId, thumb);
    }

    @Transactional
    public void deletePhoto(UUID userId, UUID tripId, UUID photoId) {
        requireOwnedTrip(tripId, userId);
        PhotoEntity photo = photoRepository.findByIdAndTripId(photoId, tripId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));

        List<String> faceThumbKeys = faceRepository.findAllByPhotoId(photoId).stream()
                .map(FaceEntity::getThumbKey)
                .toList();

        photoRepository.delete(photo);
        userRepository.releaseStorage(userId, photo.getSizeBytes());
        deleteQuietly(photo.getStorageKey());
        deleteQuietly(photo.getThumbKey());
        for (String faceKey : faceThumbKeys) {
            deleteQuietly(faceKey);
        }
    }

    private PhotoEntity uploadSingle(UUID userId, UUID tripId, MultipartFile file) {
        ImageValidationService.ValidatedImage validated = imageValidationService.validate(file);
        long sizeBytes = validated.bytes().length;

        int reserved = userRepository.tryReserveStorage(userId, sizeBytes, quotaBytes);
        if (reserved == 0) {
            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "Storage quota exceeded (limit: " + quotaBytes + " bytes)"
            );
        }

        UUID photoId = UUID.randomUUID();
        String storageKey = "trips/" + tripId + "/originals/" + photoId + "." + validated.extension();
        String thumbKey = "trips/" + tripId + "/thumbs/" + photoId + ".jpg";

        try {
            byte[] thumbBytes = thumbnailService.createJpegThumbnail(validated.image());
            storageService.saveBytes(storageKey, validated.bytes());
            storageService.saveBytes(thumbKey, thumbBytes);

            PhotoEntity entity = new PhotoEntity(
                    photoId,
                    tripId,
                    validated.displayFilename(),
                    validated.contentType(),
                    sizeBytes,
                    storageKey,
                    thumbKey,
                    Instant.now()
            );
            return photoRepository.saveAndFlush(entity);
        } catch (RuntimeException ex) {
            deleteQuietly(storageKey);
            deleteQuietly(thumbKey);
            userRepository.releaseStorage(userId, sizeBytes);
            throw ex;
        }
    }

    private void scheduleIndexingAfterCommit(List<UUID> photoIds) {
        if (photoIds.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    photoIds.forEach(photoIndexingWorker::indexPhotoAsync);
                }
            });
        } else {
            photoIds.forEach(photoIndexingWorker::indexPhotoAsync);
        }
    }

    private PhotoPageResponse buildPageResponse(UUID tripId, Pageable pageable, String baseFilePath) {
        Page<PhotoEntity> page = photoRepository.findAllByTripIdOrderByCreatedAtDesc(tripId, pageable);
        List<PhotoResponse> items = page.getContent().stream()
                .map(p -> toResponse(p, baseFilePath + p.getId() + "/file"))
                .toList();

        Map<String, Long> counts = new LinkedHashMap<>();
        for (IndexStatus status : IndexStatus.values()) {
            counts.put(status.name(), photoRepository.countByTripIdAndIndexStatus(tripId, status));
        }

        return new PhotoPageResponse(
                items,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                counts
        );
    }

    private LoadedPhoto loadPhotoFileInternal(UUID tripId, UUID photoId, boolean thumb) {
        PhotoEntity photo = photoRepository.findByIdAndTripId(photoId, tripId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));

        String key = thumb ? photo.getThumbKey() : photo.getStorageKey();
        MediaType mediaType = thumb ? MediaType.IMAGE_JPEG : MediaType.parseMediaType(photo.getContentType());
        Resource resource = storageService.loadAsResource(key);
        return new LoadedPhoto(resource, mediaType);
    }

    private TripEntity requireOwnedTrip(UUID tripId, UUID userId) {
        return tripRepository.findByIdAndOwnerId(tripId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Trip not found"));
    }

    private TripEntity requireSharedTrip(String token) {
        return tripRepository.findByShareTokenAndIsSharedTrue(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shared trip not found"));
    }

    private PhotoResponse toResponse(PhotoEntity photo, String fileUrl) {
        return new PhotoResponse(
                photo.getId(),
                photo.getTripId(),
                photo.getOriginalFilename(),
                photo.getContentType(),
                photo.getSizeBytes(),
                photo.getIndexStatus(),
                photo.getIndexError(),
                fileUrl + "?variant=thumb",
                fileUrl,
                photo.getCreatedAt()
        );
    }

    private void deleteQuietly(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            storageService.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Failed to clean up stored object {}", key, ex);
        }
    }

    public record LoadedPhoto(Resource resource, MediaType mediaType) {}
}
