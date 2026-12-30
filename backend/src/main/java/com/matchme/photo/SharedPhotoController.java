package com.matchme.photo;

import com.matchme.photo.PhotoDtos.PhotoPageResponse;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.UUID;

/**
 * Public read-only photo endpoints for trips that have sharing enabled.
 */
@RestController
@RequestMapping("/api/shared/{token}/photos")
public class SharedPhotoController {

    private static final int MAX_PAGE_SIZE = 100;

    private final PhotoService photoService;

    public SharedPhotoController(PhotoService photoService) {
        this.photoService = photoService;
    }

    @GetMapping
    public PhotoPageResponse list(
            @PathVariable String token,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "40") int size
    ) {
        int boundedSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        int boundedPage = Math.max(0, page);
        return photoService.listSharedPhotos(token, PageRequest.of(boundedPage, boundedSize));
    }

    @GetMapping("/{photoId}/file")
    public ResponseEntity<Resource> getFile(
            @PathVariable String token,
            @PathVariable UUID photoId,
            @RequestParam(defaultValue = "original") String variant
    ) {
        boolean thumb = "thumb".equalsIgnoreCase(variant);
        PhotoService.LoadedPhoto loaded = photoService.loadSharedPhotoFile(token, photoId, thumb);
        return ResponseEntity.ok()
                .contentType(loaded.mediaType())
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(15)).cachePublic())
                .body(loaded.resource());
    }
}
