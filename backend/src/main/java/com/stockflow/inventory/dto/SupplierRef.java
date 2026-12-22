package com.stockflow.inventory.dto;

import com.stockflow.catalog.domain.Supplier;

public record SupplierRef(Long id, String name) {

    /** null với phiếu không có nhà cung cấp. */
    public static SupplierRef of(Supplier supplier) {
        return supplier == null ? null : new SupplierRef(supplier.getId(), supplier.getName());
    }
}
