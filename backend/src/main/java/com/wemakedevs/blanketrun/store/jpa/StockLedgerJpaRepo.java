package com.wemakedevs.blanketrun.store.jpa;

import com.wemakedevs.blanketrun.model.StockLedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockLedgerJpaRepo extends JpaRepository<StockLedgerEntry, String> {
}
