package com.matchme.photo;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;

/**
 * Validates uploaded still images against the v1 allow-list (JPEG, PNG, WebP)
 * and confirms the payload actually decodes as an image (prevents spoofed Content-Type headers).
 */
@Service
public class ImageValidationService {

    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    public ValidatedImage validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded file must not be empty");
        }

        String contentType = file.getContentType() == null
                ? ""
                : file.getContentType().trim().toLowerCase(Locale.ROOT);
        String extension = ALLOWED_TYPES.get(contentType);
        if (extension == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "Only JPEG, PNG, and WebP images are supported"
            );
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read uploaded file");
        }

        BufferedImage decoded;
        try {
            decoded = ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is not a valid readable image");
        }
        if (decoded == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File content could not be decoded as an image");
        }

        String safeFilename = sanitizeFilename(file.getOriginalFilename(), extension);
        return new ValidatedImage(bytes, contentType, extension, safeFilename, decoded);
    }

    private String sanitizeFilename(String original, String fallbackExt) {
        if (original == null || original.isBlank()) {
            return "photo." + fallbackExt;
        }
        // Strip directory segments if a client sends a full path.
        String base = original.replace('\\', '/');
        int lastSlash = base.lastIndexOf('/');
        if (lastSlash >= 0) {
            base = base.substring(lastSlash + 1);
        }
        base = base.trim();
        if (base.isEmpty()) {
            return "photo." + fallbackExt;
        }
        return base.length() > 255 ? base.substring(base.length() - 255) : base;
    }

    public record ValidatedImage(
            byte[] bytes,
            String contentType,
            String extension,
            String displayFilename,
            BufferedImage image
    ) {}
}
