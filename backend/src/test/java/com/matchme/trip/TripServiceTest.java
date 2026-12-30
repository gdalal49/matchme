package com.matchme.trip;

import com.matchme.auth.UserRepository;
import com.matchme.indexing.FaceRepository;
import com.matchme.photo.PhotoEntity;
import com.matchme.photo.PhotoRepository;
import com.matchme.storage.StorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripServiceTest {

    @Mock
    private TripRepository tripRepository;
    @Mock
    private PhotoRepository photoRepository;
    @Mock
    private FaceRepository faceRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private StorageService storageService;

    @InjectMocks
    private TripService tripService;

    @Test
    void toggleShareCreatesTokenThenRevokesOnDisable() {
        UUID ownerId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        TripEntity trip = new TripEntity(tripId, ownerId, "Manali", "Winter trip", Instant.now());

        when(tripRepository.findByIdAndOwnerId(tripId, ownerId)).thenReturn(Optional.of(trip));

        TripDtos.ShareStatusResponse enabled = tripService.toggleShare(ownerId, tripId, true);
        assertThat(enabled.shared()).isTrue();
        assertThat(enabled.shareToken()).isNotBlank();

        TripDtos.ShareStatusResponse disabled = tripService.toggleShare(ownerId, tripId, false);
        assertThat(disabled.shared()).isFalse();
        assertThat(disabled.shareToken()).isNull();
    }

    @Test
    void deleteTripReclaimsQuotaAndDeletesStoredFiles() {
        UUID ownerId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        TripEntity trip = new TripEntity(tripId, ownerId, "Manali", null, Instant.now());
        PhotoEntity p1 = new PhotoEntity(UUID.randomUUID(), tripId, "1.jpg", "image/jpeg", 1000L, "k1", "t1", Instant.now());
        PhotoEntity p2 = new PhotoEntity(UUID.randomUUID(), tripId, "2.jpg", "image/jpeg", 2500L, "k2", "t2", Instant.now());

        when(tripRepository.findByIdAndOwnerId(tripId, ownerId)).thenReturn(Optional.of(trip));
        when(photoRepository.findAllByTripId(tripId)).thenReturn(List.of(p1, p2));
        when(faceRepository.findAllByPhotoId(p1.getId())).thenReturn(List.of());
        when(faceRepository.findAllByPhotoId(p2.getId())).thenReturn(List.of());

        tripService.deleteTrip(ownerId, tripId);

        verify(tripRepository).delete(trip);
        verify(userRepository).releaseStorage(ownerId, 3500L);
        verify(storageService).delete("k1");
        verify(storageService).delete("t1");
        verify(storageService).delete("k2");
        verify(storageService).delete("t2");
    }
}
