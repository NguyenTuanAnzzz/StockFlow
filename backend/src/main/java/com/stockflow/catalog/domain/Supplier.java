package com.stockflow.catalog.domain;

import com.stockflow.common.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Nhà cung cấp (data-model.md supplier, FR-024). Tên và số điện thoại được trùng; không có xóa (FR-025). */
@Entity
@Table(name = "supplier")
public class Supplier extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    /** Giữ nguyên cách người dùng viết, ví dụ "0912.345.678". */
    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    /** Cột database tự sinh (chỉ giữ chữ số của phone), chỉ dùng trong câu tìm kiếm (research R5). */
    @Column(name = "phone_digits", insertable = false, updatable = false, length = 15)
    private String phoneDigits;

    @Column(name = "address", length = 255)
    private String address;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CatalogStatus status;

    /** Cột database tự sinh (tên bỏ dấu, chữ thường), chỉ dùng trong câu tìm kiếm (research R5). */
    @Column(name = "search_text", insertable = false, updatable = false)
    private String searchText;

    protected Supplier() {
    }

    public static Supplier create(String name, String phone, String address) {
        Supplier supplier = new Supplier();
        supplier.edit(name, phone, address);
        supplier.status = CatalogStatus.ACTIVE;
        return supplier;
    }

    public void edit(String name, String phone, String address) {
        this.name = name;
        this.phone = phone;
        this.address = address;
    }

    public void changeStatus(CatalogStatus status) {
        this.status = status;
    }

    public boolean isActive() {
        return status == CatalogStatus.ACTIVE;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public String getAddress() {
        return address;
    }

    public CatalogStatus getStatus() {
        return status;
    }
}
