package com.matchme.search;

import com.matchme.search.SearchDtos.PersonClusterResponse;
import com.matchme.search.SearchDtos.SearchRequest;
import com.matchme.search.SearchDtos.SearchResponse;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Public read-only people cluster and search endpoints for shared trip links.
 * Visitors can click any detected face, search by text, or upload a temporary selfie.
 */
@RestController
@RequestMapping("/api/shared/{token}")
public class SharedSearchController {

    private final SearchService searchService;

    public SharedSearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/people")
    public List<PersonClusterResponse> listPeople(@PathVariable String token) {
        return searchService.listSharedPeople(token);
    }

    @GetMapping("/people/{faceId}/thumb")
    public ResponseEntity<Resource> getFaceThumb(
            @PathVariable String token,
            @PathVariable UUID faceId
    ) {
        SearchService.LoadedFaceThumb loaded = searchService.loadSharedFaceThumb(token, faceId);
        return ResponseEntity.ok()
                .contentType(loaded.mediaType())
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(15)).cachePublic())
                .body(loaded.resource());
    }

    @PostMapping("/search")
    public SearchResponse search(
            @PathVariable String token,
            @RequestBody SearchRequest request
    ) {
        return searchService.searchSharedTrip(token, request);
    }

    @PostMapping("/search/selfie")
    public SearchResponse searchWithSelfie(
            @PathVariable String token,
            @RequestParam("referenceImage") MultipartFile referenceImage,
            @RequestParam(required = false) String text,
            @RequestParam(required = false) Double minTextScore,
            @RequestParam(required = false) Double minFaceScore,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return searchService.searchSharedTripWithSelfie(
                token, text, referenceImage, minTextScore, minFaceScore, page, size
        );
    }
}
