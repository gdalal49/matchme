package com.matchme.indexing;

import com.matchme.common.config.AppProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Thin HTTP client calling the self-hosted OpenCLIP + InsightFace Docker container.
 * Uses Spring's built-in {@link RestClient} — no Spring AI dependency needed.
 */
@Component
public class AiServiceClient {

    private final RestClient restClient;
    private final int clipDimension;
    private final int faceDimension;

    @Autowired
    public AiServiceClient(AppProperties properties) {
        AppProperties.Ai ai = properties.ai();
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(Math.max(1000, ai.connectTimeoutMs())));
        requestFactory.setReadTimeout(Duration.ofMillis(Math.max(2000, ai.readTimeoutMs())));

        this.restClient = RestClient.builder()
                .baseUrl(ai.baseUrl())
                .requestFactory(requestFactory)
                .build();
        this.clipDimension = ai.clipDimension();
        this.faceDimension = ai.faceDimension();
    }

    // Package-private constructor for MockRestServiceServer tests.
    AiServiceClient(RestClient restClient, int clipDimension, int faceDimension) {
        this.restClient = restClient;
        this.clipDimension = clipDimension;
        this.faceDimension = faceDimension;
    }

    public float[] embedImage(byte[] imageBytes, String filename) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", namedResource(imageBytes, filename));

        try {
            EmbeddingPayload response = restClient.post()
                    .uri("/embed/image")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(EmbeddingPayload.class);
            return validateVector(response, clipDimension, "CLIP image");
        } catch (RestClientException ex) {
            throw new AiServiceException("AI service /embed/image call failed", ex);
        }
    }

    public float[] embedText(String text) {
        try {
            EmbeddingPayload response = restClient.post()
                    .uri("/embed/text")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("text", text))
                    .retrieve()
                    .body(EmbeddingPayload.class);
            return validateVector(response, clipDimension, "CLIP text");
        } catch (RestClientException ex) {
            throw new AiServiceException("AI service /embed/text call failed", ex);
        }
    }

    public List<DetectedFace> detectFaces(byte[] imageBytes, String filename) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", namedResource(imageBytes, filename));

        try {
            FaceDetectPayload response = restClient.post()
                    .uri("/faces/detect")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(FaceDetectPayload.class);
            if (response == null || response.faces() == null) {
                return List.of();
            }
            return response.faces().stream()
                    .map(f -> {
                        if (f.bbox() == null || f.bbox().size() != 4) {
                            throw new AiServiceException("AI service returned invalid face bbox");
                        }
                        if (f.embedding() == null || f.embedding().length != faceDimension) {
                            throw new AiServiceException(
                                    "Face embedding dimension mismatch: expected " + faceDimension
                            );
                        }
                        return new DetectedFace(
                                f.bbox().get(0),
                                f.bbox().get(1),
                                f.bbox().get(2),
                                f.bbox().get(3),
                                f.score(),
                                f.embedding()
                        );
                    })
                    .toList();
        } catch (RestClientException ex) {
            throw new AiServiceException("AI service /faces/detect call failed", ex);
        }
    }

    private float[] validateVector(EmbeddingPayload payload, int expectedDim, String label) {
        if (payload == null || payload.embedding() == null) {
            throw new AiServiceException("AI service returned empty " + label + " embedding");
        }
        if (payload.embedding().length != expectedDim) {
            throw new AiServiceException(
                    label + " embedding dimension mismatch: expected " + expectedDim
                            + " but got " + payload.embedding().length
            );
        }
        return payload.embedding();
    }

    private ByteArrayResource namedResource(byte[] bytes, String filename) {
        String safeName = (filename == null || filename.isBlank()) ? "image.jpg" : filename;
        return new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return safeName;
            }
        };
    }

    record EmbeddingPayload(float[] embedding, int dim) {}

    record FaceItemPayload(List<Float> bbox, float score, float[] embedding) {}

    record FaceDetectPayload(List<FaceItemPayload> faces) {}

    public record DetectedFace(
            float bboxX,
            float bboxY,
            float bboxW,
            float bboxH,
            float score,
            float[] embedding
    ) {}
}
