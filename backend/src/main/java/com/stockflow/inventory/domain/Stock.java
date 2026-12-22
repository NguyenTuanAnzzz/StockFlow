package com.stockflow.inventory.domain;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.warehouse.domain.Warehouse;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * Tồn hiện tại của một SKU ở một kho (data-model.md stock). Entity chỉ để đọc:
 * con số chỉ đổi qua StockPostingService, cùng lúc với một dòng thẻ kho (FR-030, research R2).
 */
@Entity
@Immutable
@Table(name = "stock")
public class Stock {

    @EmbeddedId
    private StockId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", insertable = false, updatable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sku_id", insertable = false, updatable = false)
    private Sku sku;

    @Column(name = "quantity", nullable = false)
    private long quantity;

    protected Stock() {
    }

    public StockId getId() {
        return id;
    }

    public Warehouse getWarehouse() {
        return warehouse;
    }

    public Sku getSku() {
        return sku;
    }

    public long getQuantity() {
        return quantity;
    }
}
