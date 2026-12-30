package com.matchme.search;

import com.matchme.common.config.AppProperties;
import com.matchme.indexing.AiServiceClient;
import com.matchme.indexing.FaceRepository;
import com.matchme.photo.ImageValidationService;
import com.matchme.storage.StorageService;
import com.matchme.trip.TripEntity;
import com.matchme.trip.TripRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchServiceTest {

    @Mock
    private TripRepository tripRepository;
    @Mock
    private FaceRepository faceRepository;
    @Mock
    private StorageService storageService;
    @Mock
    private AiServiceClient aiServiceClient;
    @Mock
    private NamedParameterJdbcTemplate jdbc;

    private SearchService searchService;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties(
                new AppProperties.Jwt("test-secret-key-that-is-at-least-32-bytes-long", 60),
                new AppProperties.Storage("./target/test-storage", 1024L, 480),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Ai("http://localhost:8000", 512, 512, 0.2, 0.45, 0.5, 5000, 30000)
        );
        searchService = new SearchService(
                tripRepository,
                faceRepository,
                storageService,
                new ImageValidationService(),
                aiServiceClient,
                jdbc,
                props
        );
    }

    @Test
    void sharedTripRejectsUseMySelfieFlag() {
        TripEntity trip = new TripEntity(UUID.randomUUID(), UUID.randomUUID(), "Goa", null, Instant.now());
        when(tripRepository.findByShareTokenAndIsSharedTrue("tok123")).thenReturn(Optional.of(trip));

        SearchDtos.SearchRequest req = new SearchDtos.SearchRequest("sunset", true, null, null, null, null, 0, 20);

        assertThatThrownBy(() -> searchService.searchSharedTrip("tok123", req))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
