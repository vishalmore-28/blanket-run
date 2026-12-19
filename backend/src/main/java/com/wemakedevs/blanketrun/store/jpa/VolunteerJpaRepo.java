package com.wemakedevs.blanketrun.store.jpa;

import com.wemakedevs.blanketrun.model.Volunteer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VolunteerJpaRepo extends JpaRepository<Volunteer, String> {
}
