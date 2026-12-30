package com.matchme.photo;

import com.matchme.common.config.AppProperties;
import com.matchme.storage.StorageException;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Generates aspect-ratio-preserving JPEG thumbnails for fast photo grid rendering.
 */
@Service
public class ThumbnailService {

    private final int maxPx;

    public ThumbnailService(AppProperties properties) {
        this.maxPx = properties.storage().thumbnailMaxPx() > 0
                ? properties.storage().thumbnailMaxPx()
                : 480;
    }

    public byte[] createJpegThumbnail(BufferedImage source) {
        // Flatten transparency (PNG / WebP alpha channel) onto a white RGB background before JPEG encoding.
        BufferedImage rgbSource = toOpaqueRgb(source);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Thumbnails.of(rgbSource)
                    .size(maxPx, maxPx)
                    .keepAspectRatio(true)
                    .outputFormat("jpg")
                    .outputQuality(0.82)
                    .toOutputStream(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new StorageException("Failed to generate photo thumbnail", ex);
        }
    }

    private BufferedImage toOpaqueRgb(BufferedImage source) {
        if (source.getType() == BufferedImage.TYPE_INT_RGB) {
            return source;
        }
        BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(source, 0, 0, null);
        } finally {
            g.dispose();
        }
        return rgb;
    }
}
