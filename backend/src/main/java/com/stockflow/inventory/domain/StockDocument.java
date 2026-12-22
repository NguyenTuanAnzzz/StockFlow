package com.stockflow.inventory.domain;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.catalog.domain.Supplier;
import com.stockflow.common.persistence.AuditedEntity;
import com.stockflow.warehouse.domain.Warehouse;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Phiếu nhập hoặc phiếu xuất (data-model.md stock_document). Số phiếu, loại, kho và phiếu gốc không đổi sau khi tạo.
 * Phiếu đã xác nhận hoặc đã hủy là chỉ đọc; trigger trong V3 chặn thêm một lớp ở database.
 */
@Entity
@Table(name = "stock_document")
public class StockDocument extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, updatable = false, length = 20)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 10)
    private DocumentKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 20)
    private DocumentReason reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false, updatable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    @Column(name = "document_date", nullable = false)
    private LocalDate documentDate;

    @Column(name = "note", length = 500)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DocumentStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "compensates_id", updatable = false)
    private StockDocument compensates;

    @Column(name = "confirmed_by")
    private Long confirmedBy;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_by")
    private Long cancelledBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<StockDocumentLine> lines = new ArrayList<>();

    protected StockDocument() {
    }

    /** @param compensates phiếu gốc nếu đây là phiếu bù, ngược lại là null */
    public static StockDocument create(String code, DocumentKind kind, Warehouse warehouse, StockDocument compensates) {
        StockDocument document = new StockDocument();
        document.code = code;
        document.kind = kind;
        document.warehouse = warehouse;
        document.compensates = compensates;
        document.status = DocumentStatus.DRAFT;
        return document;
    }

    /** Service đã kiểm reason khớp kind và nhà cung cấp chỉ có với SUPPLIER trước khi gọi. */
    public void edit(DocumentReason reason, Supplier supplier, LocalDate documentDate, String note) {
        requireDraft();
        this.reason = reason;
        this.supplier = supplier;
        this.documentDate = documentDate;
        this.note = note;
    }

    public record LineContent(Sku sku, int quantity) {
    }

    /**
     * Thay danh sách dòng theo đúng thứ tự đưa vào. Dòng của SKU đã có thì giữ và cập nhật, không xóa rồi thêm lại:
     * Hibernate chạy lệnh thêm trước lệnh xóa, sẽ vi phạm "mỗi SKU một dòng" (research R10).
     */
    public void replaceLines(List<LineContent> contents) {
        requireDraft();
        Map<Long, StockDocumentLine> existing = new HashMap<>();
        lines.forEach(line -> existing.put(line.getSku().getId(), line));
        List<StockDocumentLine> next = new ArrayList<>();
        for (int position = 0; position < contents.size(); position++) {
            LineContent content = contents.get(position);
            StockDocumentLine line = existing.get(content.sku().getId());
            if (line == null) {
                line = new StockDocumentLine(this, content.sku(), content.quantity(), position);
            } else {
                line.change(content.quantity(), position);
            }
            next.add(line);
        }
        lines.clear();
        lines.addAll(next);
    }

    public void confirm(Long userId, Instant at) {
        requireDraft();
        this.status = DocumentStatus.CONFIRMED;
        this.confirmedBy = userId;
        this.confirmedAt = at;
    }

    public void cancel(Long userId, Instant at) {
        requireDraft();
        this.status = DocumentStatus.CANCELLED;
        this.cancelledBy = userId;
        this.cancelledAt = at;
    }

    /** Service trả DOCUMENT_NOT_DRAFT cho người dùng; tới được đây khi đã khóa sổ là lỗi lập trình. */
    private void requireDraft() {
        if (!isDraft()) {
            throw new IllegalStateException("Document is not a draft: " + id);
        }
    }

    public boolean isDraft() {
        return status == DocumentStatus.DRAFT;
    }

    public boolean isCompensation() {
        return compensates != null;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public DocumentKind getKind() {
        return kind;
    }

    public DocumentReason getReason() {
        return reason;
    }

    public Warehouse getWarehouse() {
        return warehouse;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public LocalDate getDocumentDate() {
        return documentDate;
    }

    public String getNote() {
        return note;
    }

    public DocumentStatus getStatus() {
        return status;
    }

    public StockDocument getCompensates() {
        return compensates;
    }

    public Long getConfirmedBy() {
        return confirmedBy;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Long getCancelledBy() {
        return cancelledBy;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public List<StockDocumentLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
