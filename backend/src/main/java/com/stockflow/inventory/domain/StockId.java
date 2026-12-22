package com.stockflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/** Khóa ghép của stock: mỗi cặp kho và SKU có một dòng. */
@Embeddable
public class StockId implements Serializable {

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "sku_id", nullable = false)
    private Long skuId;

    protected StockId() {
    }

    public StockId(Long warehouseId, Long skuId) {
        this.warehouseId = warehouseId;
        this.skuId = skuId;
    }

    public Long getWarehouseId() {
        return warehouseId;
    }

    public Long getSkuId() {
        return skuId;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof StockId that
                && Objects.equals(warehouseId, that.warehouseId) && Objects.equals(skuId, that.skuId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(warehouseId, skuId);
    }
}
