package com.matchme.photo;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PhotoRepository extends JpaRepository<PhotoEntity, UUID> {

    Page<PhotoEntity> findAllByTripIdOrderByCreatedAtDesc(UUID tripId, Pageable pageable);

    List<PhotoEntity> findAllByTripId(UUID tripId);

    Optional<PhotoEntity> findByIdAndTripId(UUID id, UUID tripId);

    long countByTripId(UUID tripId);

    long countByTripIdAndIndexStatus(UUID tripId, IndexStatus indexStatus);
}
