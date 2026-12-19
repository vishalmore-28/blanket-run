package com.wemakedevs.blanketrun.store.jpa;

import com.wemakedevs.blanketrun.model.VolunteerClaim;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VolunteerClaimJpaRepo extends JpaRepository<VolunteerClaim, String> {
}
