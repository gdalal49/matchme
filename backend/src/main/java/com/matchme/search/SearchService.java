package com.matchme.search;

import com.matchme.common.config.AppProperties;
import com.matchme.indexing.AiServiceClient;
import com.matchme.indexing.FaceEntity;
import com.matchme.indexing.FaceRepository;
import com.matchme.indexing.PgVectorSupport;
import com.matchme.photo.ImageValidationService;
import com.matchme.photo.IndexStatus;
import com.matchme.search.SearchDtos.PersonClusterResponse;
import com.matchme.search.SearchDtos.SearchRequest;
import com.matchme.search.SearchDtos.SearchResponse;
import com.matchme.search.SearchDtos.SearchResultItem;
import com.matchme.storage.StorageService;
import com.matchme.trip.TripEntity;
import com.matchme.trip.TripRepository;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Runs pgvector cosine-similarity queries for text search, face matching, cluster filtering,
 * and combined (face + text) hybrid search scoped strictly to a single trip.
 */
@Service
public class SearchService {

    private static final int DEFAULT_PAGE_SIZE = 40;
    private static final int MAX_PAGE_SIZE = 100;

    private final TripRepository tripRepository;
    private final FaceRepository faceRepository;
    private final StorageService storageService;
    private final ImageValidationService imageValidationService;
    private final AiServiceClient aiServiceClient;
    private final NamedParameterJdbcTemplate jdbc;
    private final int clipDimension;
    private final int faceDimension;
    private final double defaultMinTextScore;
    private final double defaultMinFaceScore;

    public SearchService(
            TripRepository tripRepository,
            FaceRepository faceRepository,
            StorageService storageService,
            ImageValidationService imageValidationService,
            AiServiceClient aiServiceClient,
            NamedParameterJdbcTemplate jdbc,
            AppProperties properties
    ) {
        this.tripRepository = tripRepository;
        this.faceRepository = faceRepository;
        this.storageService = storageService;
        this.imageValidationService = imageValidationService;
        this.aiServiceClient = aiServiceClient;
        this.jdbc = jdbc;
        this.clipDimension = properties.ai().clipDimension();
        this.faceDimension = properties.ai().faceDimension();
        this.defaultMinTextScore = properties.ai().minTextScore();
        this.defaultMinFaceScore = properties.ai().minFaceScore();
    }

    @Transactional(readOnly = true)
    public SearchResponse searchOwnerTrip(UUID userId, UUID tripId, SearchRequest request) {
        requireOwnedTrip(tripId, userId);
        return executeSearch(tripId, userId, request, null, "/api/trips/" + tripId + "/photos/");
    }

    @Transactional(readOnly = true)
    public SearchResponse searchOwnerTripWithSelfie(
            UUID userId,
            UUID tripId,
            String text,
            MultipartFile referenceImage,
            Double minTextScore,
            Double minFaceScore,
            Integer page,
            Integer size
    ) {
        requireOwnedTrip(tripId, userId);
        float[] refFaceVec = extractReferenceFaceVector(referenceImage);
        SearchRequest request = new SearchRequest(text, false, null, null, minTextScore, minFaceScore, page, size);
        return executeSearch(tripId, userId, request, refFaceVec, "/api/trips/" + tripId + "/photos/");
    }

    @Transactional(readOnly = true)
    public SearchResponse searchSharedTrip(String token, SearchRequest request) {
        TripEntity trip = requireSharedTrip(token);
        if (request.useMySelfie()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "useMySelfie is only available for authenticated owners; upload a referenceImage instead"
            );
        }
        return executeSearch(trip.getId(), null, request, null, "/api/shared/" + token + "/photos/");
    }

    @Transactional(readOnly = true)
    public SearchResponse searchSharedTripWithSelfie(
            String token,
            String text,
            MultipartFile referenceImage,
            Double minTextScore,
            Double minFaceScore,
            Integer page,
            Integer size
    ) {
        TripEntity trip = requireSharedTrip(token);
        float[] refFaceVec = extractReferenceFaceVector(referenceImage);
        SearchRequest request = new SearchRequest(text, false, null, null, minTextScore, minFaceScore, page, size);
        return executeSearch(trip.getId(), null, request, refFaceVec, "/api/shared/" + token + "/photos/");
    }

    @Transactional(readOnly = true)
    public List<PersonClusterResponse> listOwnerPeople(UUID userId, UUID tripId) {
        requireOwnedTrip(tripId, userId);
        return listPeopleInternal(tripId, "/api/trips/" + tripId + "/people/");
    }

    @Transactional(readOnly = true)
    public List<PersonClusterResponse> listSharedPeople(String token) {
        TripEntity trip = requireSharedTrip(token);
        return listPeopleInternal(trip.getId(), "/api/shared/" + token + "/people/");
    }

    @Transactional(readOnly = true)
    public LoadedFaceThumb loadOwnerFaceThumb(UUID userId, UUID tripId, UUID faceId) {
        requireOwnedTrip(tripId, userId);
        return loadFaceThumbInternal(tripId, faceId);
    }

    @Transactional(readOnly = true)
    public LoadedFaceThumb loadSharedFaceThumb(String token, UUID faceId) {
        TripEntity trip = requireSharedTrip(token);
        return loadFaceThumbInternal(trip.getId(), faceId);
    }

    private SearchResponse executeSearch(
            UUID tripId,
            UUID userId,
            SearchRequest request,
            float[] uploadedFaceVector,
            String basePhotoUrl
    ) {
        String textQuery = (request.text() == null || request.text().isBlank()) ? null : request.text().trim();
        int page = request.page() == null ? 0 : Math.max(0, request.page());
        int size = request.size() == null ? DEFAULT_PAGE_SIZE : Math.max(1, Math.min(request.size(), MAX_PAGE_SIZE));
        double minText = request.minTextScore() != null ? request.minTextScore() : defaultMinTextScore;
        double minFace = request.minFaceScore() != null ? request.minFaceScore() : defaultMinFaceScore;

        String textLiteral = null;
        if (textQuery != null) {
            float[] clipVec = aiServiceClient.embedText(textQuery);
            textLiteral = PgVectorSupport.toLiteral(clipVec, clipDimension);
        }

        String faceMode = "none";
        String faceVectorLiteral = null;
        UUID clusterIdFilter = null;

        if (uploadedFaceVector != null) {
            faceMode = "uploaded_selfie";
            faceVectorLiteral = PgVectorSupport.toLiteral(uploadedFaceVector, faceDimension);
        } else if (request.clusterId() != null) {
            faceMode = "cluster";
            clusterIdFilter = request.clusterId();
        } else if (request.faceId() != null) {
            faceMode = "face";
            faceVectorLiteral = loadFaceEmbeddingLiteral(tripId, request.faceId());
        } else if (request.useMySelfie()) {
            faceMode = "my_selfie";
            faceVectorLiteral = loadUserSelfieEmbeddingLiteral(userId);
        }

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tripId", tripId)
                .addValue("limit", size)
                .addValue("offset", page * size);

        StringBuilder sql = new StringBuilder();
        StringBuilder countSql = new StringBuilder();

        String textScoreExpr = textLiteral != null
                ? "(1 - (p.clip_embedding <=> CAST(:textVec AS vector)))"
                : "NULL::double precision";
        if (textLiteral != null) {
            params.addValue("textVec", textLiteral).addValue("minText", minText);
        }

        String faceScoreJoin = "";
        String faceScoreExpr = "NULL::double precision";
        String matchScoreExpr;

        if (clusterIdFilter != null) {
            params.addValue("clusterId", clusterIdFilter);
            faceScoreJoin = """
                    INNER JOIN (
                        SELECT photo_id, 1.0::double precision AS face_score
                          FROM faces
                         WHERE trip_id = :tripId AND cluster_id = :clusterId
                         GROUP BY photo_id
                    ) fm ON fm.photo_id = p.id
                    """;
            faceScoreExpr = "fm.face_score";
        } else if (faceVectorLiteral != null) {
            params.addValue("faceVec", faceVectorLiteral).addValue("minFace", minFace);
            faceScoreJoin = """
                    INNER JOIN (
                        SELECT photo_id, MAX(1 - (embedding <=> CAST(:faceVec AS vector))) AS face_score
                          FROM faces
                         WHERE trip_id = :tripId
                           AND (1 - (embedding <=> CAST(:faceVec AS vector))) >= :minFace
                         GROUP BY photo_id
                    ) fm ON fm.photo_id = p.id
                    """;
            faceScoreExpr = "fm.face_score";
        }

        boolean hasText = textLiteral != null;
        boolean hasFace = clusterIdFilter != null || faceVectorLiteral != null;
        if (hasText && hasFace) {
            matchScoreExpr = "(0.5 * (" + textScoreExpr + ") + 0.5 * (" + faceScoreExpr + "))";
        } else if (hasText) {
            matchScoreExpr = textScoreExpr;
        } else if (hasFace) {
            matchScoreExpr = faceScoreExpr;
        } else {
            matchScoreExpr = "1.0::double precision";
        }

        StringBuilder where = new StringBuilder(" WHERE p.trip_id = :tripId ");
        if (hasText) {
            where.append(" AND p.index_status = 'READY' AND p.clip_embedding IS NOT NULL ");
            where.append(" AND ").append(textScoreExpr).append(" >= :minText ");
        }

        sql.append("SELECT p.id, p.trip_id, p.original_filename, p.content_type, p.size_bytes, p.index_status, ")
                .append("p.created_at, ")
                .append(textScoreExpr).append(" AS text_score, ")
                .append(faceScoreExpr).append(" AS face_score, ")
                .append(matchScoreExpr).append(" AS match_score ")
                .append("FROM photos p ")
                .append(faceScoreJoin)
                .append(where)
                .append("ORDER BY match_score DESC, p.created_at DESC ")
                .append("LIMIT :limit OFFSET :offset");

        countSql.append("SELECT COUNT(*) FROM photos p ")
                .append(faceScoreJoin)
                .append(where);

        Long total = jdbc.queryForObject(countSql.toString(), params, Long.class);
        long totalElements = total != null ? total : 0L;

        List<SearchResultItem> items = jdbc.query(sql.toString(), params, (rs, rowNum) -> {
            UUID photoId = rs.getObject("id", UUID.class);
            String fileUrl = basePhotoUrl + photoId + "/file";
            Double textScore = (Double) rs.getObject("text_score");
            Double faceScore = (Double) rs.getObject("face_score");
            double matchScore = rs.getDouble("match_score");
            return new SearchResultItem(
                    photoId,
                    rs.getObject("trip_id", UUID.class),
                    rs.getString("original_filename"),
                    rs.getString("content_type"),
                    rs.getLong("size_bytes"),
                    IndexStatus.valueOf(rs.getString("index_status")),
                    textScore,
                    faceScore,
                    matchScore,
                    fileUrl + "?variant=thumb",
                    fileUrl,
                    rs.getTimestamp("created_at").toInstant()
            );
        });

        return new SearchResponse(items, page, size, totalElements, textQuery, faceMode);
    }

    private List<PersonClusterResponse> listPeopleInternal(UUID tripId, String baseThumbUrl) {
        MapSqlParameterSource params = new MapSqlParameterSource("tripId", tripId);
        return jdbc.query(
                """
                WITH ranked AS (
                    SELECT cluster_id,
                           id AS face_id,
                           photo_id,
                           thumb_key,
                           COUNT(*) OVER (PARTITION BY cluster_id) AS face_count,
                           ROW_NUMBER() OVER (PARTITION BY cluster_id ORDER BY (thumb_key IS NOT NULL) DESC, id ASC) AS rn
                      FROM faces
                     WHERE trip_id = :tripId
                       AND cluster_id IS NOT NULL
                )
                SELECT cluster_id, face_count, face_id, photo_id
                  FROM ranked
                 WHERE rn = 1
                 ORDER BY face_count DESC, cluster_id ASC
                """,
                params,
                (rs, rowNum) -> {
                    UUID sampleFaceId = rs.getObject("face_id", UUID.class);
                    return new PersonClusterResponse(
                            rs.getObject("cluster_id", UUID.class),
                            rs.getLong("face_count"),
                            sampleFaceId,
                            rs.getObject("photo_id", UUID.class),
                            baseThumbUrl + sampleFaceId + "/thumb"
                    );
                }
        );
    }

    private LoadedFaceThumb loadFaceThumbInternal(UUID tripId, UUID faceId) {
        FaceEntity face = faceRepository.findByIdAndTripId(faceId, tripId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Face not found"));
        if (face.getThumbKey() == null || !storageService.exists(face.getThumbKey())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Face thumbnail not available");
        }
        return new LoadedFaceThumb(storageService.loadAsResource(face.getThumbKey()), MediaType.IMAGE_JPEG);
    }

    private float[] extractReferenceFaceVector(MultipartFile referenceImage) {
        ImageValidationService.ValidatedImage validated = imageValidationService.validate(referenceImage);
        List<AiServiceClient.DetectedFace> faces =
                aiServiceClient.detectFaces(validated.bytes(), validated.displayFilename());
        if (faces.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "No face detected in the reference selfie"
            );
        }
        return faces.getFirst().embedding();
    }

    private String loadFaceEmbeddingLiteral(UUID tripId, UUID faceId) {
        List<String> rows = jdbc.query(
                "SELECT embedding::text AS vec FROM faces WHERE id = :faceId AND trip_id = :tripId",
                new MapSqlParameterSource("faceId", faceId).addValue("tripId", tripId),
                (rs, rowNum) -> rs.getString("vec")
        );
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Selected face not found in this trip");
        }
        return rows.getFirst();
    }

    private String loadUserSelfieEmbeddingLiteral(UUID userId) {
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        List<String> rows = jdbc.query(
                "SELECT reference_face_embedding::text AS vec FROM users WHERE id = :userId AND reference_face_embedding IS NOT NULL",
                new MapSqlParameterSource("userId", userId),
                (rs, rowNum) -> rs.getString("vec")
        );
        if (rows.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Reference selfie embedding is not set yet. Upload a selfie first."
            );
        }
        return rows.getFirst();
    }

    private TripEntity requireOwnedTrip(UUID tripId, UUID userId) {
        return tripRepository.findByIdAndOwnerId(tripId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Trip not found"));
    }

    private TripEntity requireSharedTrip(String token) {
        return tripRepository.findByShareTokenAndIsSharedTrue(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shared trip not found"));
    }

    public record LoadedFaceThumb(Resource resource, MediaType mediaType) {}
}
