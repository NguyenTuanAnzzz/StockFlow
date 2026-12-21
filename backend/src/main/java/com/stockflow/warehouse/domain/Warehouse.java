package com.stockflow.warehouse.domain;

import com.stockflow.common.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Kho (data-model.md warehouse). Mã kho không đổi sau khi tạo (FR-002), nên không có setter cho code.
 * Ràng buộc định dạng và duy nhất của mã nằm ở database; DTO chuẩn hóa trước khi tới đây.
 */
@Entity
@Table(name = "warehouse")
public class Warehouse extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, updatable = false, length = 20)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "address", nullable = false, length = 255)
    private String address;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private WarehouseStatus status;

    protected Warehouse() {
    }

    public static Warehouse create(String normalizedCode, String name, String address) {
        Warehouse warehouse = new Warehouse();
        warehouse.code = normalizedCode;
        warehouse.name = name;
        warehouse.address = address;
        warehouse.status = WarehouseStatus.ACTIVE;
        return warehouse;
    }

    public void rename(String name, String address) {
        this.name = name;
        this.address = address;
    }

    public void changeStatus(WarehouseStatus status) {
        this.status = status;
    }

    public boolean isActive() {
        return status == WarehouseStatus.ACTIVE;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public WarehouseStatus getStatus() {
        return status;
    }
}
