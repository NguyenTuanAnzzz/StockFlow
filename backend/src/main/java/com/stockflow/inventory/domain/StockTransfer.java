package com.stockflow.inventory.domain;

import com.stockflow.catalog.domain.Sku;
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
 * Phiếu chuyển kho (data-model.md stock_transfer). Số phiếu và kho đi không đổi sau khi tạo; nội dung chỉ sửa được khi
 * còn nháp. Trigger trong V4 chặn thêm một lớp ở database.
 */
@Entity
@Table(name = "stock_transfer")
public class StockTransfer extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, updatable = false, length = 20)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_warehouse_id", nullable = false, updatable = false)
    private Warehouse fromWarehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_warehouse_id", nullable = false)
    private Warehouse toWarehouse;

    @Column(name = "document_date", nullable = false)
    private LocalDate documentDate;

    @Column(name = "note", length = 500)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TransferStatus status;

    @Column(name = "shipped_by")
    private Long shippedBy;

    @Column(name = "shipped_at")
    private Instant shippedAt;

    @Column(name = "received_by")
    private Long receivedBy;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Column(name = "returned_by")
    private Long returnedBy;

    @Column(name = "returned_at")
    private Instant returnedAt;

    @Column(name = "return_reason", length = 500)
    private String returnReason;

    @Column(name = "cancelled_by")
    private Long cancelledBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @OneToMany(mappedBy = "transfer", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<StockTransferLine> lines = new ArrayList<>();

    protected StockTransfer() {
    }

    public static StockTransfer create(String code, Warehouse fromWarehouse) {
        StockTransfer transfer = new StockTransfer();
        transfer.code = code;
        transfer.fromWarehouse = fromWarehouse;
        transfer.status = TransferStatus.DRAFT;
        return transfer;
    }

    /** Service đã kiểm kho đến khác kho đi và đang hoạt động trước khi gọi. */
    public void edit(Warehouse toWarehouse, LocalDate documentDate, String note) {
        require(TransferStatus.DRAFT);
        this.toWarehouse = toWarehouse;
        this.documentDate = documentDate;
        this.note = note;
    }

    public record LineContent(Sku sku, int quantity) {
    }

    /** Thay danh sách dòng theo thứ tự đưa vào; dòng của SKU đã có thì giữ lại, lý do ở {@link StockDocument#replaceLines}. */
    public void replaceLines(List<LineContent> contents) {
        require(TransferStatus.DRAFT);
        Map<Long, StockTransferLine> existing = new HashMap<>();
        lines.forEach(line -> existing.put(line.getSku().getId(), line));
        List<StockTransferLine> next = new ArrayList<>();
        for (int position = 0; position < contents.size(); position++) {
            LineContent content = contents.get(position);
            StockTransferLine line = existing.get(content.sku().getId());
            if (line == null) {
                line = new StockTransferLine(this, content.sku(), content.quantity(), position);
            } else {
                line.change(content.quantity(), position);
            }
            next.add(line);
        }
        lines.clear();
        lines.addAll(next);
    }

    public void ship(Long userId, Instant at) {
        require(TransferStatus.DRAFT);
        this.status = TransferStatus.IN_TRANSIT;
        this.shippedBy = userId;
        this.shippedAt = at;
    }

    /** Gọi sau khi số thực nhận của mọi dòng đã ghi xuống database (research R5). */
    public void receive(Long userId, Instant at) {
        require(TransferStatus.IN_TRANSIT);
        this.status = TransferStatus.RECEIVED;
        this.receivedBy = userId;
        this.receivedAt = at;
    }

    public void returnToSource(Long userId, Instant at, String reason) {
        require(TransferStatus.IN_TRANSIT);
        this.status = TransferStatus.RETURNED;
        this.returnedBy = userId;
        this.returnedAt = at;
        this.returnReason = reason;
    }

    public void cancel(Long userId, Instant at) {
        require(TransferStatus.DRAFT);
        this.status = TransferStatus.CANCELLED;
        this.cancelledBy = userId;
        this.cancelledAt = at;
    }

    /** Service trả mã lỗi cho người dùng trước; tới được đây khi sai trạng thái là lỗi lập trình. */
    private void require(TransferStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Transfer " + id + " is " + status + ", expected " + expected);
        }
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public Warehouse getFromWarehouse() {
        return fromWarehouse;
    }

    public Warehouse getToWarehouse() {
        return toWarehouse;
    }

    public LocalDate getDocumentDate() {
        return documentDate;
    }

    public String getNote() {
        return note;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public Long getShippedBy() {
        return shippedBy;
    }

    public Instant getShippedAt() {
        return shippedAt;
    }

    public Long getReceivedBy() {
        return receivedBy;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Long getReturnedBy() {
        return returnedBy;
    }

    public Instant getReturnedAt() {
        return returnedAt;
    }

    public String getReturnReason() {
        return returnReason;
    }

    public Long getCancelledBy() {
        return cancelledBy;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public List<StockTransferLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
