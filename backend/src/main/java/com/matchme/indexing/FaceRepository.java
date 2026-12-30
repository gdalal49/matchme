package com.matchme.indexing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FaceRepository extends JpaRepository<FaceEntity, UUID> {

    List<FaceEntity> findAllByPhotoId(UUID photoId);

    Optional<FaceEntity> findByIdAndTripId(UUID id, UUID tripId);

    void deleteAllByPhotoId(UUID photoId);
}
