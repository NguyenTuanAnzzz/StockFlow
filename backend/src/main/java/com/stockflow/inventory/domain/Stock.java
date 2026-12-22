package com.stockflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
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

    @Column(name = "quantity", nullable = false)
    private long quantity;

    protected Stock() {
    }

    public StockId getId() {
        return id;
    }

    public long getQuantity() {
        return quantity;
    }
}
