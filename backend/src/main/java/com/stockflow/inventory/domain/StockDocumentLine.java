package com.stockflow.inventory.domain;

import com.stockflow.catalog.domain.Sku;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Một SKU và số lượng trên phiếu (data-model.md stock_document_line). Mỗi SKU có tối đa một dòng (FR-008). */
@Entity
@Table(name = "stock_document_line")
public class StockDocumentLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false, updatable = false)
    private StockDocument document;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sku_id", nullable = false, updatable = false)
    private Sku sku;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    /** Thứ tự người dùng nhập, từ 0; là chỉ số i trong lỗi lines[i]. */
    @Column(name = "position", nullable = false)
    private int position;

    protected StockDocumentLine() {
    }

    StockDocumentLine(StockDocument document, Sku sku, int quantity, int position) {
        this.document = document;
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

    public StockDocument getDocument() {
        return document;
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
}
