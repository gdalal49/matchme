package com.matchme.trip;

import com.matchme.auth.UserRepository;
import com.matchme.indexing.FaceEntity;
import com.matchme.indexing.FaceRepository;
import com.matchme.photo.IndexStatus;
import com.matchme.photo.PhotoEntity;
import com.matchme.photo.PhotoRepository;
import com.matchme.storage.StorageService;
import com.matchme.trip.TripDtos.CreateTripRequest;
import com.matchme.trip.TripDtos.ShareStatusResponse;
import com.matchme.trip.TripDtos.SharedTripResponse;
import com.matchme.trip.TripDtos.TripResponse;
import com.matchme.trip.TripDtos.UpdateTripRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TripService {

    private static final Logger log = LoggerFactory.getLogger(TripService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final TripRepository tripRepository;
    private final PhotoRepository photoRepository;
    private final FaceRepository faceRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;

    public TripService(
            TripRepository tripRepository,
            PhotoRepository photoRepository,
            FaceRepository faceRepository,
            UserRepository userRepository,
            StorageService storageService
    ) {
        this.tripRepository = tripRepository;
        this.photoRepository = photoRepository;
        this.faceRepository = faceRepository;
        this.userRepository = userRepository;
        this.storageService = storageService;
    }

    @Transactional(readOnly = true)
    public List<TripResponse> listTrips(UUID ownerId) {
        return tripRepository.findAllByOwnerIdOrderByCreatedAtDesc(ownerId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public TripResponse createTrip(UUID ownerId, CreateTripRequest request) {
        String description = request.description() == null ? null : request.description().trim();
        TripEntity trip = new TripEntity(
                UUID.randomUUID(),
                ownerId,
                request.name().trim(),
                description,
                Instant.now()
        );
        tripRepository.save(trip);
        return toResponse(trip);
    }

    @Transactional(readOnly = true)
    public TripResponse getTrip(UUID ownerId, UUID tripId) {
        return toResponse(requireOwnedTrip(tripId, ownerId));
    }

    @Transactional
    public TripResponse updateTrip(UUID ownerId, UUID tripId, UpdateTripRequest request) {
        TripEntity trip = requireOwnedTrip(tripId, ownerId);
        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trip name must not be blank");
            }
            trip.setName(trimmed);
        }
        if (request.description() != null) {
            trip.setDescription(request.description().trim());
        }
        tripRepository.save(trip);
        return toResponse(trip);
    }

    @Transactional
    public void deleteTrip(UUID ownerId, UUID tripId) {
        TripEntity trip = requireOwnedTrip(tripId, ownerId);
        List<PhotoEntity> photos = photoRepository.findAllByTripId(tripId);
        long reclaimedBytes = photos.stream().mapToLong(PhotoEntity::getSizeBytes).sum();

        List<String> keysToDelete = new ArrayList<>();
        for (PhotoEntity photo : photos) {
            keysToDelete.add(photo.getStorageKey());
            keysToDelete.add(photo.getThumbKey());
            for (FaceEntity face : faceRepository.findAllByPhotoId(photo.getId())) {
                keysToDelete.add(face.getThumbKey());
            }
        }

        // Cascading FK deletes photos and faces rows in PostgreSQL.
        tripRepository.delete(trip);
        if (reclaimedBytes > 0) {
            userRepository.releaseStorage(ownerId, reclaimedBytes);
        }
        for (String key : keysToDelete) {
            deleteQuietly(key);
        }
    }

    @Transactional
    public ShareStatusResponse toggleShare(UUID ownerId, UUID tripId, boolean enabled) {
        TripEntity trip = requireOwnedTrip(tripId, ownerId);
        if (enabled) {
            trip.setShared(true);
            if (trip.getShareToken() == null || trip.getShareToken().isBlank()) {
                trip.setShareToken(generateShareToken());
            }
        } else {
            trip.setShared(false);
            trip.setShareToken(null);
        }
        tripRepository.save(trip);
        return new ShareStatusResponse(trip.getId(), trip.isShared(), trip.getShareToken());
    }

    @Transactional(readOnly = true)
    public SharedTripResponse getSharedTrip(String token) {
        TripEntity trip = tripRepository.findByShareTokenAndIsSharedTrue(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shared trip not found"));
        long count = photoRepository.countByTripId(trip.getId());
        return new SharedTripResponse(trip.getName(), trip.getDescription(), count, trip.getCreatedAt());
    }

    private TripEntity requireOwnedTrip(UUID tripId, UUID ownerId) {
        return tripRepository.findByIdAndOwnerId(tripId, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Trip not found"));
    }

    private TripResponse toResponse(TripEntity trip) {
        long total = photoRepository.countByTripId(trip.getId());
        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (IndexStatus status : IndexStatus.values()) {
            statusCounts.put(status.name(), photoRepository.countByTripIdAndIndexStatus(trip.getId(), status));
        }
        return new TripResponse(
                trip.getId(),
                trip.getName(),
                trip.getDescription(),
                trip.isShared(),
                trip.getShareToken(),
                total,
                statusCounts,
                trip.getCreatedAt()
        );
    }

    private String generateShareToken() {
        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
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
}
