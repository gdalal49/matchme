package com.matchme.trip;

import com.matchme.auth.AuthenticatedUser;
import com.matchme.trip.TripDtos.CreateTripRequest;
import com.matchme.trip.TripDtos.ShareStatusResponse;
import com.matchme.trip.TripDtos.ShareToggleRequest;
import com.matchme.trip.TripDtos.TripResponse;
import com.matchme.trip.TripDtos.UpdateTripRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @GetMapping
    public List<TripResponse> list(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return tripService.listTrips(currentUser.id());
    }

    @PostMapping
    public ResponseEntity<TripResponse> create(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody CreateTripRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tripService.createTrip(currentUser.id(), request));
    }

    @GetMapping("/{tripId}")
    public TripResponse get(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId
    ) {
        return tripService.getTrip(currentUser.id(), tripId);
    }

    @PatchMapping("/{tripId}")
    public TripResponse update(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @Valid @RequestBody UpdateTripRequest request
    ) {
        return tripService.updateTrip(currentUser.id(), tripId, request);
    }

    @DeleteMapping("/{tripId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId
    ) {
        tripService.deleteTrip(currentUser.id(), tripId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{tripId}/share")
    public ShareStatusResponse toggleShare(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID tripId,
            @RequestBody ShareToggleRequest request
    ) {
        return tripService.toggleShare(currentUser.id(), tripId, request.enabled());
    }
}
