package com.stockflow.inventory.domain;

import com.stockflow.catalog.domain.Sku;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Một SKU trên phiếu chuyển: số đã chuyển, và sau khi nhận là số thực nhận (data-model.md stock_transfer_line). */
@Entity
@Table(name = "stock_transfer_line")
public class StockTransferLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transfer_id", nullable = false, updatable = false)
    private StockTransfer transfer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sku_id", nullable = false, updatable = false)
    private Sku sku;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    /** Thứ tự người dùng nhập, từ 0; là chỉ số i trong lỗi lines[i]. */
    @Column(name = "position", nullable = false)
    private int position;

    /**
     * Null tới khi kho đến nhận. Ba cột nhận hàng được ghi bằng một câu SQL cho cả phiếu, trước khi đổi trạng thái phiếu
     * (research R5), nên Hibernate chỉ đọc.
     */
    @Column(name = "received_quantity", insertable = false, updatable = false)
    private Integer receivedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "loss_reason", length = 20, insertable = false, updatable = false)
    private LossReason lossReason;

    @Column(name = "loss_note", length = 200, insertable = false, updatable = false)
    private String lossNote;

    protected StockTransferLine() {
    }

    StockTransferLine(StockTransfer transfer, Sku sku, int quantity, int position) {
        this.transfer = transfer;
        this.sku = sku;
        this.quantity = quantity;
        this.position = position;
    }

    void change(int quantity, int position) {
        this.quantity = quantity;
        this.position = position;
    }

    public Long getId() {
        return id;
    }

    public StockTransfer getTransfer() {
        return transfer;
    }

    public Sku getSku() {
        return sku;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getPosition() {
        return position;
    }

    public Integer getReceivedQuantity() {
        return receivedQuantity;
    }

    public LossReason getLossReason() {
        return lossReason;
    }

    public String getLossNote() {
        return lossNote;
    }
}
