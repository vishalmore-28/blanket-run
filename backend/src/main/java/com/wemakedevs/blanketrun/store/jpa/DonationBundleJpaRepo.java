package com.wemakedevs.blanketrun.store.jpa;

import com.wemakedevs.blanketrun.model.BundleStatus;
import com.wemakedevs.blanketrun.model.DonationBundle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface DonationBundleJpaRepo extends JpaRepository<DonationBundle, String> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE DonationBundle b
            SET b.status = :newStatus,
                b.claimedByVolunteer = :volunteer,
                b.targetShelterId = :shelterId,
                b.updatedAt = :updatedAt,
                b.version = b.version + 1
            WHERE b.id = :bundleId
              AND b.version = :expectedVersion
              AND b.status = :expectedStatus
            """)
    int atomicTransition(
            @Param("bundleId") String bundleId,
            @Param("expectedVersion") long expectedVersion,
            @Param("expectedStatus") BundleStatus expectedStatus,
            @Param("newStatus") BundleStatus newStatus,
            @Param("volunteer") String volunteer,
            @Param("shelterId") String shelterId,
            @Param("updatedAt") Instant updatedAt
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE DonationBundle b
            SET b.blanketCount = b.blanketCount - :claimBlankets,
                b.jacketCount = b.jacketCount - :claimJackets,
                b.updatedAt = :updatedAt,
                b.version = b.version + 1
            WHERE b.id = :bundleId
              AND b.version = :expectedVersion
              AND b.status = 'AVAILABLE'
              AND b.blanketCount >= :claimBlankets
              AND b.jacketCount >= :claimJackets
            """)
    int atomicSplitDecrement(
            @Param("bundleId") String bundleId,
            @Param("expectedVersion") long expectedVersion,
            @Param("claimBlankets") int claimBlankets,
            @Param("claimJackets") int claimJackets,
            @Param("updatedAt") Instant updatedAt
    );
}
