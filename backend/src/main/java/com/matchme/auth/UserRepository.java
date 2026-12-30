package com.matchme.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * Atomically reserves storage bytes if the user stays within {@code quotaBytes}.
     * Returns 1 when reserved, or 0 when the upload would exceed the quota.
     * Prevents race conditions when multiple uploads arrive concurrently.
     *
     * <p>{@code flushAutomatically = true} is critical: without it, {@code clearAutomatically = true}
     * wipes previously persisted entities (e.g., earlier photos in a batch upload) before they are flushed!
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE UserEntity u
               SET u.storageUsedBytes = u.storageUsedBytes + :delta
             WHERE u.id = :userId
               AND u.storageUsedBytes + :delta <= :quotaBytes
            """)
    int tryReserveStorage(
            @Param("userId") UUID userId,
            @Param("delta") long delta,
            @Param("quotaBytes") long quotaBytes
    );

    /**
     * Atomically returns previously reserved storage bytes (clamped at 0).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE UserEntity u
               SET u.storageUsedBytes = CASE
                   WHEN u.storageUsedBytes >= :delta THEN u.storageUsedBytes - :delta
                   ELSE 0
               END
             WHERE u.id = :userId
            """)
    int releaseStorage(
            @Param("userId") UUID userId,
            @Param("delta") long delta
    );
}
