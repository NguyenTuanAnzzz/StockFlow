package com.stockflow.catalog.domain;

import com.stockflow.common.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Một biến thể của sản phẩm (data-model.md sku, FR-016). Không chuyển được sang sản phẩm khác (FR-019). */
@Entity
@Table(name = "sku")
public class Sku extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Column(name = "variant", nullable = false, length = 100)
    private String variant;

    @Column(name = "unit", nullable = false, length = 20)
    private String unit;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CatalogStatus status;

    /** Cột database tự sinh (mã và biến thể bỏ dấu, chữ thường), chỉ dùng trong câu tìm kiếm (research R5). */
    @Column(name = "search_text", insertable = false, updatable = false)
    private String searchText;

    protected Sku() {
    }

    public static Sku create(Product product, String normalizedCode, String variant, String unit) {
        Sku sku = new Sku();
        sku.product = product;
        sku.edit(normalizedCode, variant, unit);
        sku.status = CatalogStatus.ACTIVE;
        return sku;
    }

    /** Service đã kiểm quy tắc "đã có chứng từ thì giữ mã và đơn vị tính" (FR-018) trước khi gọi. */
    public void edit(String normalizedCode, String variant, String unit) {
        this.code = normalizedCode;
        this.variant = variant;
        this.unit = unit;
    }

    public void changeStatus(CatalogStatus status) {
        this.status = status;
    }

    public boolean isActive() {
        return status == CatalogStatus.ACTIVE;
    }

    /** Dùng được cho chứng từ mới: cả SKU và sản phẩm đều đang sử dụng. Tính khi đọc, không lưu cột (research R9). */
    public boolean isUsable() {
        return isActive() && product.isActive();
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public String getCode() {
        return code;
    }

    public String getVariant() {
        return variant;
    }

    public String getUnit() {
        return unit;
    }

    public CatalogStatus getStatus() {
        return status;
    }
}
