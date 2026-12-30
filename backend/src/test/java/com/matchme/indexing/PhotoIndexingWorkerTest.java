package com.matchme.indexing;

import com.matchme.common.config.AppProperties;
import com.matchme.photo.IndexStatus;
import com.matchme.photo.PhotoEntity;
import com.matchme.photo.PhotoRepository;
import com.matchme.storage.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PhotoIndexingWorkerTest {

    @Mock
    private PhotoRepository photoRepository;
    @Mock
    private FaceRepository faceRepository;
    @Mock
    private StorageService storageService;
    @Mock
    private AiServiceClient aiServiceClient;
    @Mock
    private FaceCropService faceCropService;
    @Mock
    private FaceClusteringService faceClusteringService;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private TransactionTemplate transactionTemplate;

    private PhotoIndexingWorker worker;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties(
                new AppProperties.Jwt("test-secret-key-that-is-at-least-32-bytes-long", 60),
                new AppProperties.Storage("./target/test-storage", 1024L, 480),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Ai("http://localhost:8000", 3, 3, 0.2, 0.45, 0.5, 5000, 30000)
        );
        lenient().when(transactionTemplate.execute(any())).thenAnswer(inv -> {
            TransactionCallback<?> cb = inv.getArgument(0);
            return cb.doInTransaction(null);
        });
        worker = new PhotoIndexingWorker(
                photoRepository,
                faceRepository,
                storageService,
                aiServiceClient,
                faceCropService,
                faceClusteringService,
                jdbcTemplate,
                transactionTemplate,
                props
        );
    }

    @Test
    void indexPhotoMarksReadyAndStoresVectorsAndFaces() {
        UUID photoId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        UUID clusterId = UUID.randomUUID();
        PhotoEntity photo = new PhotoEntity(
                photoId, tripId, "beach.jpg", "image/jpeg", 1234L,
                "trips/" + tripId + "/originals/" + photoId + ".jpg",
                "trips/" + tripId + "/thumbs/" + photoId + ".jpg",
                Instant.now()
        );

        when(photoRepository.findById(photoId)).thenReturn(Optional.of(photo));
        when(storageService.loadAsResource(photo.getStorageKey())).thenReturn(new ByteArrayResource(new byte[]{1, 2, 3}));
        when(aiServiceClient.embedImage(any(), eq("beach.jpg"))).thenReturn(new float[]{0.1f, 0.2f, 0.3f});
        when(aiServiceClient.detectFaces(any(), eq("beach.jpg"))).thenReturn(List.of(
                new AiServiceClient.DetectedFace(0.1f, 0.1f, 0.2f, 0.2f, 0.99f, new float[]{0.4f, 0.5f, 0.6f})
        ));
        when(faceCropService.cropFaceThumbnail(any(byte[].class), eq(0.1f), eq(0.1f), eq(0.2f), eq(0.2f)))
                .thenReturn(new byte[]{9, 9});
        when(faceRepository.findAllByPhotoId(photoId)).thenReturn(List.of());
        when(faceClusteringService.assignCluster(eq(tripId), anyString())).thenReturn(clusterId);

        worker.indexPhoto(photoId);

        assertThat(photo.getIndexStatus()).isEqualTo(IndexStatus.READY);
        assertThat(photo.getIndexError()).isNull();
        verify(jdbcTemplate).update(contains("UPDATE photos SET clip_embedding"), eq("[0.1,0.2,0.3]"), eq(photoId));
        verify(jdbcTemplate).update(
                contains("INSERT INTO faces"),
                any(UUID.class), eq(photoId), eq(tripId),
                eq(0.1f), eq(0.1f), eq(0.2f), eq(0.2f),
                anyString(), eq(clusterId), eq("[0.4,0.5,0.6]")
        );
    }

    @Test
    void indexPhotoMarksFailedWhenAiServiceThrows() {
        UUID photoId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        PhotoEntity photo = new PhotoEntity(
                photoId, tripId, "beach.jpg", "image/jpeg", 1234L,
                "k1", "t1", Instant.now()
        );

        when(photoRepository.findById(photoId)).thenReturn(Optional.of(photo));
        when(storageService.loadAsResource("k1")).thenReturn(new ByteArrayResource(new byte[]{1, 2, 3}));
        when(aiServiceClient.embedImage(any(), eq("beach.jpg"))).thenThrow(new AiServiceException("container down"));

        worker.indexPhoto(photoId);

        assertThat(photo.getIndexStatus()).isEqualTo(IndexStatus.FAILED);
        assertThat(photo.getIndexError()).contains("container down");
    }
}
