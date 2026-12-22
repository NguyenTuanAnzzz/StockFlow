package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.StockLedgerEntry;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Không kế thừa JpaRepository để không có sẵn hàm xóa. Chỉ StockPostingService được gọi save (research R2). */
public interface StockLedgerRepository extends Repository<StockLedgerEntry, Long> {

    StockLedgerEntry save(StockLedgerEntry entry);

    /** Những SKU trong danh sách đã có ít nhất một dòng thẻ kho ở kho này. */
    @Query("select distinct e.skuId from StockLedgerEntry e where e.warehouseId = :warehouseId and e.skuId in :skuIds")
    List<Long> findSkuIdsWithEntries(@Param("warehouseId") Long warehouseId, @Param("skuIds") Collection<Long> skuIds);
}
