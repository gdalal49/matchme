package com.matchme.storage;

import com.matchme.common.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalStorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalStorageService createService() {
        AppProperties props = new AppProperties(
                new AppProperties.Jwt("test-secret-key-that-is-at-least-32-bytes-long", 60),
                new AppProperties.Storage(tempDir.toString(), 1024L, 480),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Ai("http://localhost:8000", 512, 512, 0.2, 0.45, 0.5, 5000, 30000)
        );
        return new LocalStorageService(props);
    }

    @Test
    void savesLoadsAndDeletesObject() throws Exception {
        LocalStorageService storage = createService();
        byte[] content = "hello-photo".getBytes(StandardCharsets.UTF_8);

        storage.saveBytes("trips/t1/originals/p1.jpg", content);
        assertThat(storage.exists("trips/t1/originals/p1.jpg")).isTrue();
        assertThat(storage.loadAsResource("trips/t1/originals/p1.jpg").getContentAsByteArray())
                .isEqualTo(content);

        storage.delete("trips/t1/originals/p1.jpg");
        assertThat(storage.exists("trips/t1/originals/p1.jpg")).isFalse();
    }

    @Test
    void rejectsPathTraversalKey() {
        LocalStorageService storage = createService();
        assertThatThrownBy(() -> storage.saveBytes("../../etc/passwd", new byte[]{1}))
                .isInstanceOf(StorageException.class)
                .hasMessageContaining("path traversal");
    }
}
