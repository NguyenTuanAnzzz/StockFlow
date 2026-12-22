package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.StockLedgerEntry;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Không kế thừa JpaRepository để không có sẵn hàm xóa. Chỉ StockPostingService được gọi append (research R2). */
public interface StockLedgerRepository extends Repository<StockLedgerEntry, Long> {

    /** Ghi thêm nhiều dòng trong một câu lệnh; phần tử thứ i của các mảng tạo thành một dòng. */
    @Modifying
    @Query(value = """
            insert into stock_ledger (warehouse_id, sku_id, document_line_id, change, balance_after, confirmed_by,
                    confirmed_at)
            select :warehouseId, v.sku_id, v.document_line_id, v.change, v.balance_after, :confirmedBy, :confirmedAt
            from unnest(cast(:skuIds as bigint[]), cast(:documentLineIds as bigint[]), cast(:changes as integer[]),
                    cast(:balances as bigint[])) as v(sku_id, document_line_id, change, balance_after)
            """, nativeQuery = true)
    void append(@Param("warehouseId") Long warehouseId, @Param("skuIds") Long[] skuIds,
            @Param("documentLineIds") Long[] documentLineIds, @Param("changes") Integer[] changes,
            @Param("balances") Long[] balances, @Param("confirmedBy") Long confirmedBy,
            @Param("confirmedAt") Instant confirmedAt);

    /** Như {@link #append}, cho biến động sinh từ phiếu chuyển. */
    @Modifying
    @Query(value = """
            insert into stock_ledger (warehouse_id, sku_id, transfer_line_id, transfer_leg, change, balance_after,
                    confirmed_by, confirmed_at)
            select :warehouseId, v.sku_id, v.transfer_line_id, :leg, v.change, v.balance_after, :confirmedBy,
                    :confirmedAt
            from unnest(cast(:skuIds as bigint[]), cast(:transferLineIds as bigint[]), cast(:changes as integer[]),
                    cast(:balances as bigint[])) as v(sku_id, transfer_line_id, change, balance_after)
            """, nativeQuery = true)
    void appendTransfer(@Param("warehouseId") Long warehouseId, @Param("skuIds") Long[] skuIds,
            @Param("transferLineIds") Long[] transferLineIds, @Param("leg") String leg,
            @Param("changes") Integer[] changes, @Param("balances") Long[] balances,
            @Param("confirmedBy") Long confirmedBy, @Param("confirmedAt") Instant confirmedAt);

    /** Những SKU trong danh sách đã có ít nhất một dòng thẻ kho ở kho này. */
    @Query("select distinct e.skuId from StockLedgerEntry e where e.warehouseId = :warehouseId and e.skuId in :skuIds")
    List<Long> findSkuIdsWithEntries(@Param("warehouseId") Long warehouseId, @Param("skuIds") Collection<Long> skuIds);

    /**
     * Các dòng xác nhận từ from tới trước until, cũ trước. Sắp theo id vì id được cấp khi đang giữ khóa dòng stock, nên
     * khớp thứ tự xác nhận (research R12).
     */
    @Query(value = """
            select new com.stockflow.inventory.repository.LedgerRow(e.id, e.change, e.balanceAfter,
                    d.id, d.code, d.kind, d.status, d.reason,
                    t.id, t.code, e.transferLeg, w.id, w.code, w.name, e.confirmedBy, e.confirmedAt)
            from StockLedgerEntry e
            left join StockDocumentLine l on l.id = e.documentLineId
            left join l.document d
            left join StockTransferLine tl on tl.id = e.transferLineId
            left join tl.transfer t
            left join Warehouse w on w.id = case
                when e.transferLeg = com.stockflow.inventory.domain.TransferLeg.IN then t.fromWarehouse.id
                else t.toWarehouse.id end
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
