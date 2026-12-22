package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.StockLedgerEntry;
import org.springframework.data.repository.Repository;

/** Không kế thừa JpaRepository để không có sẵn hàm xóa. Chỉ StockPostingService được gọi save (research R2). */
public interface StockLedgerRepository extends Repository<StockLedgerEntry, Long> {

    StockLedgerEntry save(StockLedgerEntry entry);
}
