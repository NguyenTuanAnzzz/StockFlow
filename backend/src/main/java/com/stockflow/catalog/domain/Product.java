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

/** Sản phẩm (data-model.md product, FR-015). Danh mục dùng chung cho mọi kho; tồn kho tính theo {@link Sku}. */
@Entity
@Table(name = "product")
public class Product extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CatalogStatus status;

    /** Cột database tự sinh (tên bỏ dấu, chữ thường), chỉ dùng trong câu tìm kiếm (research R5). */
    @Column(name = "search_text", insertable = false, updatable = false)
    private String searchText;

    protected Product() {
    }

    public static Product create(String name, String description) {
        Product product = new Product();
        product.edit(name, description);
        product.status = CatalogStatus.ACTIVE;
        return product;
    }

    public void edit(String name, String description) {
        this.name = name;
        this.description = description;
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

    public String getDescription() {
        return description;
    }

    public CatalogStatus getStatus() {
        return status;
    }
}
