package com.stockflow.inventory.dto;

import com.stockflow.warehouse.domain.Warehouse;

public record WarehouseRef(Long id, String code, String name) {

    public static WarehouseRef of(Warehouse warehouse) {
        return new WarehouseRef(warehouse.getId(), warehouse.getCode(), warehouse.getName());
    }
}
