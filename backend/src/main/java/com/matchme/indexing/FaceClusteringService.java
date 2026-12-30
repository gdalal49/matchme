package com.matchme.indexing;

import com.matchme.common.config.AppProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Incremental cosine-similarity face clustering scoped to a single trip.
 * Matches a newly detected face embedding against existing faces in the trip;
 * if the nearest neighbor clears {@code clusterThreshold}, reuses its {@code cluster_id}.
 */
@Service
public class FaceClusteringService {

    private final JdbcTemplate jdbcTemplate;
    private final double clusterThreshold;

    public FaceClusteringService(JdbcTemplate jdbcTemplate, AppProperties properties) {
        this.jdbcTemplate = jdbcTemplate;
        this.clusterThreshold = properties.ai().clusterThreshold();
    }

    public UUID assignCluster(UUID tripId, String vectorLiteral) {
        List<UUID> matches = jdbcTemplate.query(
                """
                SELECT cluster_id
                  FROM faces
                 WHERE trip_id = ?
                   AND cluster_id IS NOT NULL
                   AND (1 - (embedding <=> CAST(? AS vector))) >= ?
                 ORDER BY embedding <=> CAST(? AS vector)
                 LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("cluster_id", UUID.class),
                tripId,
                vectorLiteral,
                clusterThreshold,
                vectorLiteral
        );
        return matches.isEmpty() ? UUID.randomUUID() : matches.getFirst();
    }
}
