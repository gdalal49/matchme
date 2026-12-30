package com.matchme.photo;

import com.matchme.auth.UserEntity;
import com.matchme.auth.UserRepository;
import com.matchme.common.config.AppProperties;
import com.matchme.indexing.FaceRepository;
import com.matchme.indexing.PhotoIndexingWorker;
import com.matchme.storage.StorageException;
import com.matchme.storage.StorageService;
import com.matchme.trip.TripEntity;
import com.matchme.trip.TripRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PhotoServiceTest {

    private static final long QUOTA_BYTES = 1_000_000L;

    @Mock
    private PhotoRepository photoRepository;
    @Mock
    private FaceRepository faceRepository;
    @Mock
    private TripRepository tripRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private StorageService storageService;
    @Mock
    private PhotoIndexingWorker photoIndexingWorker;

    private PhotoService photoService;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties(
                new AppProperties.Jwt("test-secret-key-that-is-at-least-32-bytes-long", 60),
                new AppProperties.Storage("./target/test-storage", QUOTA_BYTES, 200),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Ai("http://localhost:8000", 512, 512, 0.2, 0.45, 0.5, 5000, 30000)
        );
        photoService = new PhotoService(
                photoRepository,
                faceRepository,
                tripRepository,
                userRepository,
                storageService,
                new ImageValidationService(),
                new ThumbnailService(props),
                photoIndexingWorker,
                props
        );
    }

    private MockMultipartFile createPngFile(String name) throws Exception {
        BufferedImage img = new BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return new MockMultipartFile("files", name, "image/png", out.toByteArray());
    }

    @Test
    void uploadSavesOriginalAndThumbAndQueuesIndexing() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        TripEntity trip = new TripEntity(tripId, userId, "Goa", null, Instant.now());
        MockMultipartFile png = createPngFile("sunset.png");

        when(tripRepository.findByIdAndOwnerId(tripId, userId)).thenReturn(Optional.of(trip));
        when(userRepository.tryReserveStorage(eq(userId), anyLong(), eq(QUOTA_BYTES))).thenReturn(1);
        when(photoRepository.saveAndFlush(any(PhotoEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(userId)).thenReturn(Optional.of(
                new UserEntity(userId, "a@b.com", "hash", "A", Instant.now())
        ));

        PhotoDtos.UploadBatchResponse res = photoService.uploadPhotos(userId, tripId, List.of(png));

        assertThat(res.uploaded()).hasSize(1);
        assertThat(res.failed()).isEmpty();
        assertThat(res.uploaded().getFirst().indexStatus()).isEqualTo(IndexStatus.PENDING);
        verify(storageService, org.mockito.Mockito.times(2)).saveBytes(anyString(), any(byte[].class));
        verify(photoIndexingWorker).indexPhotoAsync(res.uploaded().getFirst().id());
    }

    @Test
    void uploadRejectsWith413WhenQuotaExceeded() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        TripEntity trip = new TripEntity(tripId, userId, "Goa", null, Instant.now());
        MockMultipartFile png = createPngFile("big.png");

        when(tripRepository.findByIdAndOwnerId(tripId, userId)).thenReturn(Optional.of(trip));
        when(userRepository.tryReserveStorage(eq(userId), anyLong(), eq(QUOTA_BYTES))).thenReturn(0);

        assertThatThrownBy(() -> photoService.uploadPhotos(userId, tripId, List.of(png)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);

        verify(storageService, never()).saveBytes(anyString(), any(byte[].class));
    }

    @Test
    void uploadReleasesQuotaWhenStorageWriteFails() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        TripEntity trip = new TripEntity(tripId, userId, "Goa", null, Instant.now());
        MockMultipartFile png = createPngFile("fail.png");

        when(tripRepository.findByIdAndOwnerId(tripId, userId)).thenReturn(Optional.of(trip));
        when(userRepository.tryReserveStorage(eq(userId), anyLong(), eq(QUOTA_BYTES))).thenReturn(1);
        doThrow(new StorageException("disk full")).when(storageService).saveBytes(anyString(), any(byte[].class));

        assertThatThrownBy(() -> photoService.uploadPhotos(userId, tripId, List.of(png)))
                .isInstanceOf(StorageException.class);

        verify(userRepository).releaseStorage(eq(userId), anyLong());
    }

    @Test
    void deleteRemovesFilesAndReleasesQuota() {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        UUID photoId = UUID.randomUUID();
        TripEntity trip = new TripEntity(tripId, userId, "Goa", null, Instant.now());
        PhotoEntity photo = new PhotoEntity(
                photoId, tripId, "p.jpg", "image/jpeg", 4096L,
                "trips/" + tripId + "/originals/" + photoId + ".jpg",
                "trips/" + tripId + "/thumbs/" + photoId + ".jpg",
                Instant.now()
        );

        when(tripRepository.findByIdAndOwnerId(tripId, userId)).thenReturn(Optional.of(trip));
        when(photoRepository.findByIdAndTripId(photoId, tripId)).thenReturn(Optional.of(photo));
        when(faceRepository.findAllByPhotoId(photoId)).thenReturn(List.of());

        photoService.deletePhoto(userId, tripId, photoId);

        verify(photoRepository).delete(photo);
        verify(userRepository).releaseStorage(userId, 4096L);
        verify(storageService).delete(photo.getStorageKey());
        verify(storageService).delete(photo.getThumbKey());
    }
}
