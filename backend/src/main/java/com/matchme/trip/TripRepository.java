package com.matchme.trip;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TripRepository extends JpaRepository<TripEntity, UUID> {

    List<TripEntity> findAllByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    Optional<TripEntity> findByIdAndOwnerId(UUID id, UUID ownerId);

    Optional<TripEntity> findByShareTokenAndIsSharedTrue(String shareToken);
}
