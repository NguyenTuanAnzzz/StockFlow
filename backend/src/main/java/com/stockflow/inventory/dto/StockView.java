package com.stockflow.inventory.dto;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.inventory.domain.Stock;

/** Tồn hiện tại của một SKU ở một kho (contracts/stock-documents-api.md "Tồn kho và thẻ kho"). */
public record StockView(WarehouseRef warehouse, Long skuId, String skuCode, String productName, String variant,
        String unit, boolean usable, long quantity) {

    public static StockView of(Stock stock) {
        Sku sku = stock.getSku();
        return new StockView(WarehouseRef.of(stock.getWarehouse()), sku.getId(), sku.getCode(),
                sku.getProduct().getName(), sku.getVariant(), sku.getUnit(), sku.isUsable(), stock.getQuantity());
    }
}
