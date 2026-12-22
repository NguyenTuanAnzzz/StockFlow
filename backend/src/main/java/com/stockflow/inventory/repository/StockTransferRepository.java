package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.StockTransfer;
import com.stockflow.inventory.domain.TransferStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockTransferRepository
        extends JpaRepository<StockTransfer, Long>, JpaSpecificationExecutor<StockTransfer> {

    /** Không nạp phiếu, để lần đọc có khóa sau đó lấy dữ liệu mới (research R3). */
    @Query("""
            select new com.stockflow.inventory.repository.TransferEnds(t.fromWarehouse.id, t.toWarehouse.id, t.status)
            from StockTransfer t where t.id = :id
            """)
    Optional<TransferEnds> findEnds(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from StockTransfer t where t.id = :id")
    Optional<StockTransfer> lockForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"fromWarehouse", "toWarehouse", "lines.sku.product"})
    Optional<StockTransfer> findWithLinesById(Long id);

    @Override
    @EntityGraph(attributePaths = {"fromWarehouse", "toWarehouse"})
    Page<StockTransfer> findAll(Specification<StockTransfer> spec, Pageable pageable);

    /** Số dòng và tổng hao hụt, một truy vấn cho cả trang. Mỗi dòng: [transfer_id, count, loss]. */
    @Query("""
            select l.transfer.id, count(l), coalesce(sum(l.quantity - l.receivedQuantity), 0)
            from StockTransferLine l where l.transfer.id in :ids group by l.transfer.id
            """)
    List<Object[]> sumLines(@Param("ids") Collection<Long> transferIds);

    /**
     * Ghi số thực nhận và hao hụt cho mọi dòng của phiếu trong một câu lệnh (research R5). Bỏ các entity đang giữ, vì
     * chúng còn số cũ: nơi gọi phải đọc lại phiếu.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            update stock_transfer_line l
            set received_quantity = v.received_quantity, loss_reason = v.loss_reason, loss_note = v.loss_note
            from unnest(cast(:lineIds as bigint[]), cast(:quantities as integer[]), cast(:lossReasons as text[]),
                        cast(:lossNotes as text[])) as v(id, received_quantity, loss_reason, loss_note)
            where l.id = v.id
            """, nativeQuery = true)
    int writeReceived(@Param("lineIds") Long[] lineIds, @Param("quantities") Integer[] quantities,
            @Param("lossReasons") String[] lossReasons, @Param("lossNotes") String[] lossNotes);

    long countByFromWarehouseIdAndStatus(Long warehouseId, TransferStatus status);

    /** Số phiếu đang chuyển đi từ kho này hoặc tới kho này (FR-030). */
    @Query("""
            select count(t) from StockTransfer t
            where t.status = com.stockflow.inventory.domain.TransferStatus.IN_TRANSIT
              and (t.fromWarehouse.id = :warehouseId or t.toWarehouse.id = :warehouseId)
            """)
    long countInTransit(@Param("warehouseId") Long warehouseId);

    /** Những SKU trong danh sách đã có trên ít nhất một phiếu chuyển, bất kể trạng thái (FR-031). */
    @Query("select distinct l.sku.id from StockTransferLine l where l.sku.id in :skuIds")
    List<Long> findUsedSkuIds(@Param("skuIds") Collection<Long> skuIds);

    @Query(value = "select nextval('transfer_number_seq')", nativeQuery = true)
    long nextTransferNumber();
}
