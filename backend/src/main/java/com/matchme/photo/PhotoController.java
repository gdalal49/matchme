package com.matchme.photo;

import com.matchme.auth.AuthenticatedUser;
import com.matchme.photo.PhotoDtos.PhotoPageResponse;
import com.matchme.photo.PhotoDtos.UploadBatchResponse;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/trips/{tripId}")
public class PhotoController {

    private static final int MAX_PAGE_SIZE = 100;

    private final PhotoService photoService;

    public PhotoController(PhotoService photoService) {
        this.photoService = photoService;
    }

    @PostMapping("/photos")
    public ResponseEntity<UploadBatchResponse> upload(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @RequestParam("files") List<MultipartFile> files
    ) {
        UploadBatchResponse response = photoService.uploadPhotos(currentUser.id(), tripId, files);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/photos")
    public PhotoPageResponse list(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "40") int size
    ) {
        int boundedSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        int boundedPage = Math.max(0, page);
        return photoService.listOwnerPhotos(currentUser.id(), tripId, PageRequest.of(boundedPage, boundedSize));
    }

    @GetMapping("/photos/{photoId}/file")
    public ResponseEntity<Resource> getFile(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @PathVariable UUID photoId,
            @RequestParam(defaultValue = "original") String variant
    ) {
        boolean thumb = "thumb".equalsIgnoreCase(variant);
        PhotoService.LoadedPhoto loaded = photoService.loadOwnerPhotoFile(currentUser.id(), tripId, photoId, thumb);
        return ResponseEntity.ok()
                .contentType(loaded.mediaType())
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .body(loaded.resource());
    }

    @DeleteMapping("/photos/{photoId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @PathVariable UUID photoId
    ) {
        photoService.deletePhoto(currentUser.id(), tripId, photoId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/reindex")
    public ResponseEntity<Map<String, Object>> reindexTrip(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId
    ) {
        int queued = photoService.reindexPendingOrFailed(currentUser.id(), tripId);
        return ResponseEntity.accepted().body(Map.of("queued", queued));
    }

    @PostMapping("/photos/{photoId}/reindex")
    public ResponseEntity<Map<String, Object>> reindexPhoto(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @PathVariable UUID photoId
    ) {
        photoService.reindexSingle(currentUser.id(), tripId, photoId);
        return ResponseEntity.accepted().body(Map.of("photoId", photoId, "status", "PENDING"));
    }
}
