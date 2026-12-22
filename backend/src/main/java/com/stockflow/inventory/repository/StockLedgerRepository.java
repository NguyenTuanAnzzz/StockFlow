package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.StockLedgerEntry;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Không kế thừa JpaRepository để không có sẵn hàm xóa. Chỉ StockPostingService được gọi save (research R2). */
public interface StockLedgerRepository extends Repository<StockLedgerEntry, Long> {

    StockLedgerEntry save(StockLedgerEntry entry);

    /** Những SKU trong danh sách đã có ít nhất một dòng thẻ kho ở kho này. */
    @Query("select distinct e.skuId from StockLedgerEntry e where e.warehouseId = :warehouseId and e.skuId in :skuIds")
    List<Long> findSkuIdsWithEntries(@Param("warehouseId") Long warehouseId, @Param("skuIds") Collection<Long> skuIds);

    /**
     * Các dòng xác nhận từ from tới trước until, cũ trước. Sắp theo id vì id được cấp khi đang giữ khóa dòng stock, nên
     * khớp thứ tự xác nhận (research R12).
     */
    @Query(value = """
            select new com.stockflow.inventory.repository.LedgerRow(e.id, e.change, e.balanceAfter,
                    d.id, d.code, d.kind, d.status, d.reason, e.confirmedBy, e.confirmedAt)
            from StockLedgerEntry e
            join StockDocumentLine l on l.id = e.documentLineId
            join l.document d
            where e.warehouseId = :warehouseId and e.skuId = :skuId
                and e.confirmedAt >= :from and e.confirmedAt < :until
            order by e.id
            """, countQuery = """
            select count(e) from StockLedgerEntry e
            where e.warehouseId = :warehouseId and e.skuId = :skuId
                and e.confirmedAt >= :from and e.confirmedAt < :until
            """)
    Page<LedgerRow> findRows(@Param("warehouseId") Long warehouseId, @Param("skuId") Long skuId,
            @Param("from") Instant from, @Param("until") Instant until, Pageable pageable);

    /** Tồn ngay trước một thời điểm; rỗng nghĩa là lúc đó SKU chưa có biến động nào ở kho. */
    @Query("""
            select e.balanceAfter from StockLedgerEntry e
            where e.warehouseId = :warehouseId and e.skuId = :skuId and e.confirmedAt < :instant
            order by e.confirmedAt desc, e.id desc limit 1
            """)
    Optional<Long> findBalanceBefore(@Param("warehouseId") Long warehouseId, @Param("skuId") Long skuId,
            @Param("instant") Instant instant);
}
