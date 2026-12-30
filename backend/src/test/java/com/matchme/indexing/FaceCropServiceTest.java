package com.matchme.indexing;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;

class FaceCropServiceTest {

    @Test
    void cropsNormalizedBoundingBoxWithPaddingAndClampsToEdges() throws Exception {
        FaceCropService service = new FaceCropService();
        BufferedImage source = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = source.createGraphics();
        g.setColor(Color.CYAN);
        g.fillRect(0, 0, 400, 300);
        g.dispose();

        // Box near top-left edge so padding tests clamping to 0.
        byte[] croppedBytes = service.cropFaceThumbnail(source, 0.02f, 0.02f, 0.25f, 0.30f);
        BufferedImage cropped = ImageIO.read(new ByteArrayInputStream(croppedBytes));

        assertThat(cropped).isNotNull();
        assertThat(cropped.getWidth()).isGreaterThan(0).isLessThanOrEqualTo(200);
        assertThat(cropped.getHeight()).isGreaterThan(0).isLessThanOrEqualTo(200);
    }
}
