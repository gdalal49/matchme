package com.matchme.trip;

import com.matchme.trip.TripDtos.SharedTripResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public read-only endpoint for shared trip links.
 */
@RestController
@RequestMapping("/api/shared")
public class SharedTripController {

    private final TripService tripService;

    public SharedTripController(TripService tripService) {
        this.tripService = tripService;
    }

    @GetMapping("/{token}")
    public SharedTripResponse getSharedTrip(@PathVariable String token) {
        return tripService.getSharedTrip(token);
    }
}
