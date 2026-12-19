package com.wemakedevs.blanketrun.store.jpa;

import com.wemakedevs.blanketrun.model.Shelter;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShelterJpaRepo extends JpaRepository<Shelter, String> {
}
