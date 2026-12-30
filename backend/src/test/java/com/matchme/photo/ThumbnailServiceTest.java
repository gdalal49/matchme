package com.matchme.photo;

import com.matchme.common.config.AppProperties;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ThumbnailServiceTest {

    @Test
    void resizesLargeTransparentPngIntoBoundedJpegThumbnail() throws Exception {
        AppProperties props = new AppProperties(
                new AppProperties.Jwt("test-secret-key-that-is-at-least-32-bytes-long", 60),
                new AppProperties.Storage("./target/test-storage", 1024L, 200),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Ai("http://localhost:8000", 512, 512, 0.2, 0.45, 0.5, 5000, 30000)
        );
        ThumbnailService thumbnailService = new ThumbnailService(props);

        BufferedImage source = new BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = source.createGraphics();
        g.setColor(new Color(20, 120, 220, 200));
        g.fillRect(0, 0, 400, 400);
        g.dispose();

        byte[] thumbBytes = thumbnailService.createJpegThumbnail(source);
        BufferedImage thumb = ImageIO.read(new ByteArrayInputStream(thumbBytes));

        assertThat(thumb).isNotNull();
        assertThat(thumb.getWidth()).isEqualTo(200);
        assertThat(thumb.getHeight()).isEqualTo(100);
    }
}
