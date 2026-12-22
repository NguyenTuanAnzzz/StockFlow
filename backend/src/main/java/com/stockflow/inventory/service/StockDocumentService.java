package com.stockflow.inventory.service;

import com.stockflow.common.config.BusinessTime;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import com.stockflow.inventory.domain.DocumentStatus;
import com.stockflow.inventory.domain.StockDocument;
import com.stockflow.inventory.dto.CreateDocumentRequest;
import com.stockflow.inventory.dto.DocumentSummary;
import com.stockflow.inventory.dto.DocumentView;
import com.stockflow.inventory.dto.UpdateDocumentRequest;
import com.stockflow.inventory.repository.StockDocumentRepository;
import com.stockflow.inventory.repository.StockRepository;
import com.stockflow.inventory.service.DocumentDraftWriter.Content;
import com.stockflow.security.Caller;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.repository.WarehouseRepository;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tạo, sửa, hủy, xóa và đọc phiếu. Phiếu nháp không ảnh hưởng tồn kho (FR-006); xác nhận ở DocumentConfirmationService. */
@Service
public class StockDocumentService {

    public static final int MAX_PAGE_SIZE = 100;

    private final StockDocumentRepository documents;
    private final StockRepository stock;
    private final WarehouseRepository warehouses;
    private final WarehouseAccessService warehouseAccess;
    private final DocumentAccess access;
    private final DocumentDraftWriter writer;
    private final DocumentViews views;
    private final Clock clock;

    public StockDocumentService(StockDocumentRepository documents, StockRepository stock,
            WarehouseRepository warehouses, WarehouseAccessService warehouseAccess, DocumentAccess access,
            DocumentDraftWriter writer, DocumentViews views, Clock clock) {
        this.documents = documents;
        this.stock = stock;
        this.warehouses = warehouses;
        this.warehouseAccess = warehouseAccess;
        this.access = access;
        this.writer = writer;
        this.views = views;
        this.clock = clock;
    }

    /** Bộ lọc danh sách; null nghĩa là không lọc theo tiêu chí đó. from, to là ngày trên phiếu, gồm cả hai đầu. */
    public record DocumentFilter(String q, DocumentKind kind, DocumentReason reason, Long warehouseId,
            DocumentStatus status, LocalDate from, LocalDate to) {
    }

    /** Mới tạo nhất trước. Phạm vi kho lọc ngay trong câu truy vấn (research R7). */
    @Transactional(readOnly = true)
    public Page<DocumentSummary> list(Caller caller, DocumentFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "id"));
        Specification<StockDocument> spec = toSpecification(filter);
        if (filter.warehouseId() != null) {
            warehouseAccess.requireReadable(caller, filter.warehouseId());
            if (!warehouses.existsById(filter.warehouseId())) {
                throw new ApiException(ErrorCode.WAREHOUSE_NOT_FOUND);
            }
            spec = spec.and((root, query, cb) -> cb.equal(root.get("warehouse").get("id"), filter.warehouseId()));
        } else if (!warehouseAccess.seesAllWarehouses(caller)) {
            List<Long> warehouseIds = warehouseAccess.accessibleWarehouseIds(caller);
            if (warehouseIds.isEmpty()) {
                return Page.empty(pageable);
            }
            spec = spec.and((root, query, cb) -> root.get("warehouse").get("id").in(warehouseIds));
        }
        Page<StockDocument> result = documents.findAll(spec, pageable);
        return new PageImpl<>(views.summaries(result.getContent()), pageable, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public DocumentView get(Caller caller, Long id) {
        access.requireReadable(caller, id);
        return views.detail(documents.findWithLinesById(id).orElseThrow());
    }

    @Transactional
    public DocumentView create(Caller caller, CreateDocumentRequest request) {
        stock.limitLockWait();
        Warehouse warehouse = warehouseAccess.lockOperable(caller, request.warehouseId(), DocumentAccess.OPERATORS);
        LocalDate date = request.documentDate() == null ? BusinessTime.today(clock) : request.documentDate();
        Content content = new Content(request.reason(), request.supplierId(), date, request.note(), request.lines());

        StockDocument document = StockDocument.create(writer.nextCode(request.kind()), request.kind(), warehouse, null);
        writer.apply(document, content);
        document.markCreated(caller.id(), BusinessTime.now(clock));
        return views.detail(documents.saveAndFlush(document));
    }

    /** Lưu toàn bộ phần sửa được. updated_at luôn đổi, nên version tăng cả khi chỉ dòng hàng đổi (research R10). */
    @Transactional
    public DocumentView update(Caller caller, Long id, UpdateDocumentRequest request) {
        StockDocument document = access.lockDraft(caller, id, request.version());
        writer.apply(document, new Content(request.reason(), request.supplierId(), request.documentDate(), request.note(),
                request.lines()));
        document.markUpdated(caller.id(), BusinessTime.now(clock));
        return views.detail(documents.saveAndFlush(document));
    }

    /** Phiếu hủy vẫn xem được, chỉ không dùng tiếp được nữa (FR-005, FR-007). */
    @Transactional
    public DocumentView cancel(Caller caller, Long id, Long version) {
        StockDocument document = access.lockDraft(caller, id, version);
        Instant now = BusinessTime.now(clock);
        document.cancel(caller.id(), now);
        document.markUpdated(caller.id(), now);
        return views.detail(documents.saveAndFlush(document));
    }

    /** Xóa hẳn phiếu nháp cùng các dòng. Số phiếu lấy từ sequence nên không bao giờ dùng lại (FR-004). */
    @Transactional
    public void delete(Caller caller, Long id, Long version) {
        documents.delete(access.lockDraft(caller, id, version));
    }

    private static Specification<StockDocument> toSpecification(DocumentFilter filter) {
        return DocumentFilters.<StockDocument>equal("kind", filter.kind())
                .and(DocumentFilters.equal("reason", filter.reason()))
                .and(DocumentFilters.equal("status", filter.status()))
                .and(DocumentFilters.codeContains(filter.q()))
                .and(DocumentFilters.documentDateBetween(filter.from(), filter.to()));
    }
}
