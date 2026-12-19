package com.wemakedevs.blanketrun.store.jpa;

import com.wemakedevs.blanketrun.model.CollectionPoint;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CollectionPointJpaRepo extends JpaRepository<CollectionPoint, String> {
}
