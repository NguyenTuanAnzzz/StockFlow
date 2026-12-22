package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.DocumentStatus;
import com.stockflow.inventory.domain.StockDocument;
import com.stockflow.inventory.dto.DocumentRef;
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
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockDocumentRepository
        extends JpaRepository<StockDocument, Long>, JpaSpecificationExecutor<StockDocument> {

    /** Chỉ đọc mã kho để kiểm quyền, không nạp phiếu, để lần đọc có khóa sau đó lấy dữ liệu mới (research R7). */
    @Query("select d.warehouse.id from StockDocument d where d.id = :id")
    Optional<Long> findWarehouseId(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from StockDocument d where d.id = :id")
    Optional<StockDocument> lockForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"warehouse", "supplier", "lines.sku.product"})
    Optional<StockDocument> findWithLinesById(Long id);

    @Override
    @EntityGraph(attributePaths = {"warehouse", "supplier"})
    Page<StockDocument> findAll(Specification<StockDocument> spec, Pageable pageable);

    /** Số dòng của mỗi phiếu, một truy vấn cho cả trang. Mỗi dòng: [document_id, count]. */
    @Query("select l.document.id, count(l) from StockDocumentLine l where l.document.id in :ids group by l.document.id")
    List<Object[]> countLines(@Param("ids") Collection<Long> documentIds);

    /** Các phiếu bù của một phiếu, mọi trạng thái, theo thứ tự lập (FR-028). */
    @Query("""
            select new com.stockflow.inventory.dto.DocumentRef(d.id, d.code, d.kind, d.status)
            from StockDocument d where d.compensates.id = :originalId order by d.id
            """)
    List<DocumentRef> findCompensations(@Param("originalId") Long originalId);

    /** Tổng đã bù của từng SKU, chỉ tính phiếu bù đã xác nhận (FR-026). Mỗi dòng: [sku_id, sum]. */
    @Query("""
            select l.sku.id, sum(l.quantity) from StockDocumentLine l
            where l.document.compensates.id = :originalId
              and l.document.status = com.stockflow.inventory.domain.DocumentStatus.CONFIRMED
            group by l.sku.id
            """)
    List<Object[]> sumCompensated(@Param("originalId") Long originalId);

    long countByWarehouseIdAndStatus(Long warehouseId, DocumentStatus status);

    /** Những SKU trong danh sách đã có trên ít nhất một phiếu, bất kể trạng thái (FR-038). */
    @Query("select distinct l.sku.id from StockDocumentLine l where l.sku.id in :skuIds")
    List<Long> findUsedSkuIds(@Param("skuIds") Collection<Long> skuIds);

    @Query(value = "select nextval('receipt_number_seq')", nativeQuery = true)
    long nextReceiptNumber();

    @Query(value = "select nextval('issue_number_seq')", nativeQuery = true)
    long nextIssueNumber();
}
