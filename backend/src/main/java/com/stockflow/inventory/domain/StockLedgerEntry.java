package com.stockflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/**
 * Một dòng thẻ kho (data-model.md stock_ledger). Chỉ đọc: ghi thêm qua StockLedgerRepository.append, không bao giờ sửa
 * hay xóa (FR-032).
 */
@Entity
@Immutable
@Table(name = "stock_ledger")
public class StockLedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "sku_id", nullable = false)
    private Long skuId;

    /** Dòng phiếu nhập, xuất sinh ra biến động; null nếu biến động đến từ phiếu chuyển. */
    @Column(name = "document_line_id")
    private Long documentLineId;

    /** Dòng phiếu chuyển sinh ra biến động; luôn đi cùng transferLeg. */
    @Column(name = "transfer_line_id")
    private Long transferLineId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_leg", length = 10)
    private TransferLeg transferLeg;

    /** Dương là nhập, âm là xuất. */
    @Column(name = "change", nullable = false)
    private int change;

    @Column(name = "balance_after", nullable = false)
    private long balanceAfter;

    @Column(name = "confirmed_by", nullable = false)
    private Long confirmedBy;

    @Column(name = "confirmed_at", nullable = false)
    private Instant confirmedAt;

    protected StockLedgerEntry() {
    }

    public Long getId() {
        return id;
    }

    public Long getWarehouseId() {
        return warehouseId;
    }

    public Long getSkuId() {
        return skuId;
    }

    public Long getDocumentLineId() {
        return documentLineId;
    }

    public Long getTransferLineId() {
        return transferLineId;
    }

    public TransferLeg getTransferLeg() {
        return transferLeg;
    }

    public int getChange() {
        return change;
    }

    public long getBalanceAfter() {
        return balanceAfter;
    }

    public Long getConfirmedBy() {
        return confirmedBy;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }
}
