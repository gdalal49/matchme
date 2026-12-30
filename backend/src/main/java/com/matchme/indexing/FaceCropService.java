package com.matchme.indexing;

import com.matchme.storage.StorageException;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Crops a padded square-ish JPEG avatar thumbnail from a photo using normalized [0..1] bbox coords.
 */
@Service
public class FaceCropService {

    private static final float PADDING_RATIO = 0.25f;
    private static final int AVATAR_MAX_PX = 200;

    public byte[] cropFaceThumbnail(byte[] imageBytes, float bboxX, float bboxY, float bboxW, float bboxH) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (source == null) {
                throw new StorageException("Could not decode image for face crop");
            }
            return cropFaceThumbnail(source, bboxX, bboxY, bboxW, bboxH);
        } catch (IOException ex) {
            throw new StorageException("Failed to crop face thumbnail", ex);
        }
    }

    public byte[] cropFaceThumbnail(BufferedImage source, float bboxX, float bboxY, float bboxW, float bboxH) {
        int imgW = source.getWidth();
        int imgH = source.getHeight();

        float padX = bboxW * PADDING_RATIO;
        float padY = bboxH * PADDING_RATIO;

        int x1 = clamp(Math.round((bboxX - padX) * imgW), 0, imgW - 1);
        int y1 = clamp(Math.round((bboxY - padY) * imgH), 0, imgH - 1);
        int x2 = clamp(Math.round((bboxX + bboxW + padX) * imgW), x1 + 1, imgW);
        int y2 = clamp(Math.round((bboxY + bboxH + padY) * imgH), y1 + 1, imgH);

        BufferedImage cropped = source.getSubimage(x1, y1, x2 - x1, y2 - y1);
        BufferedImage rgb = new BufferedImage(cropped.getWidth(), cropped.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(cropped, 0, 0, null);
        } finally {
            g.dispose();
        }

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Thumbnails.of(rgb)
                    .size(AVATAR_MAX_PX, AVATAR_MAX_PX)
                    .keepAspectRatio(true)
                    .outputFormat("jpg")
                    .outputQuality(0.85)
                    .toOutputStream(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new StorageException("Failed to encode face thumbnail", ex);
        }
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
