package com.matchme.search;

import com.matchme.auth.AuthenticatedUser;
import com.matchme.search.SearchDtos.PersonClusterResponse;
import com.matchme.search.SearchDtos.SearchRequest;
import com.matchme.search.SearchDtos.SearchResponse;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

@RestController
@RequestMapping("/api/trips/{tripId}")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/people")
    public List<PersonClusterResponse> listPeople(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId
    ) {
        return searchService.listOwnerPeople(currentUser.id(), tripId);
    }

    @GetMapping("/people/{faceId}/thumb")
    public ResponseEntity<Resource> getFaceThumb(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @PathVariable UUID faceId
    ) {
        SearchService.LoadedFaceThumb loaded = searchService.loadOwnerFaceThumb(currentUser.id(), tripId, faceId);
        return ResponseEntity.ok()
                .contentType(loaded.mediaType())
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .body(loaded.resource());
    }

    @PostMapping("/search")
    public SearchResponse search(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @RequestBody SearchRequest request
    ) {
        return searchService.searchOwnerTrip(currentUser.id(), tripId, request);
    }

    @PostMapping("/search/selfie")
    public SearchResponse searchWithSelfie(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @RequestParam("referenceImage") MultipartFile referenceImage,
            @RequestParam(required = false) String text,
            @RequestParam(required = false) Double minTextScore,
            @RequestParam(required = false) Double minFaceScore,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return searchService.searchOwnerTripWithSelfie(
                currentUser.id(), tripId, text, referenceImage, minTextScore, minFaceScore, page, size
        );
    }
}
