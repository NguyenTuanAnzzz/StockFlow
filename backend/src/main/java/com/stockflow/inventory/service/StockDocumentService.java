package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.catalog.domain.Supplier;
import com.stockflow.catalog.repository.SkuRepository;
import com.stockflow.catalog.repository.SupplierRepository;
import com.stockflow.common.config.BusinessTime;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.error.ErrorResponse.FieldError;
import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import com.stockflow.inventory.domain.StockDocument;
import com.stockflow.inventory.dto.CreateDocumentRequest;
import com.stockflow.inventory.dto.DocumentLineRequest;
import com.stockflow.inventory.dto.DocumentSummary;
import com.stockflow.inventory.dto.DocumentView;
import com.stockflow.inventory.dto.UpdateDocumentRequest;
import com.stockflow.inventory.repository.StockDocumentRepository;
import com.stockflow.inventory.repository.StockRepository;
import com.stockflow.security.Caller;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tạo, sửa và đọc phiếu. Phiếu nháp không ảnh hưởng tồn kho (FR-006); xác nhận ở DocumentConfirmationService. */
@Service
public class StockDocumentService {

    public static final int MAX_PAGE_SIZE = 100;

    private final StockDocumentRepository documents;
    private final StockRepository stock;
    private final SkuRepository skus;
    private final SupplierRepository suppliers;
    private final WarehouseAccessService warehouseAccess;
    private final DocumentAccess access;
    private final DocumentViews views;
    private final Clock clock;

    public StockDocumentService(StockDocumentRepository documents, StockRepository stock, SkuRepository skus,
            SupplierRepository suppliers, WarehouseAccessService warehouseAccess, DocumentAccess access,
            DocumentViews views, Clock clock) {
        this.documents = documents;
        this.stock = stock;
        this.skus = skus;
        this.suppliers = suppliers;
        this.warehouseAccess = warehouseAccess;
        this.access = access;
        this.views = views;
        this.clock = clock;
    }

    /** Bộ lọc danh sách; null nghĩa là không lọc theo tiêu chí đó. */
    public record DocumentFilter(DocumentKind kind) {
    }

    /** Phần người dùng nhập, giống nhau khi tạo và khi sửa. */
    private record Content(DocumentReason reason, Long supplierId, LocalDate documentDate, String note,
            List<DocumentLineRequest> lines) {
    }

    /** Mới tạo nhất trước. Phạm vi kho lọc ngay trong câu truy vấn (research R7). */
    @Transactional(readOnly = true)
    public Page<DocumentSummary> list(Caller caller, DocumentFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "id"));
        Specification<StockDocument> spec = toSpecification(filter);
        if (!warehouseAccess.seesAllWarehouses(caller)) {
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

        StockDocument document = StockDocument.create(nextCode(request.kind()), request.kind(), warehouse, null);
        apply(document, content);
        document.markCreated(caller.id(), BusinessTime.now(clock));
        return views.detail(documents.saveAndFlush(document));
    }

    /** Phiếu nhập và phiếu xuất đánh số riêng: PN-000001, PX-000001. */
    private String nextCode(DocumentKind kind) {
        return switch (kind) {
            case RECEIPT -> "PN-%06d".formatted(documents.nextReceiptNumber());
            case ISSUE -> "PX-%06d".formatted(documents.nextIssueNumber());
        };
    }

    /** Lưu toàn bộ phần sửa được. updated_at luôn đổi, nên version tăng cả khi chỉ dòng hàng đổi (research R10). */
    @Transactional
    public DocumentView update(Caller caller, Long id, UpdateDocumentRequest request) {
        StockDocument document = access.lockDraft(caller, id, request.version());
        apply(document, new Content(request.reason(), request.supplierId(), request.documentDate(), request.note(),
                request.lines()));
        document.markUpdated(caller.id(), BusinessTime.now(clock));
        return views.detail(documents.saveAndFlush(document));
    }

    /** Kiểm quy tắc lưu (contract "Quy tắc khi lưu"), gom hết lỗi rồi mới báo, sau đó ghi vào phiếu. */
    private void apply(StockDocument document, Content content) {
        List<FieldError> errors = new ArrayList<>();
        if (!content.reason().selectableByStaff() || !content.reason().allowedFor(document.getKind())) {
            errors.add(new FieldError("reason", "Loại này không dùng được cho phiếu"));
        }
        if (content.reason().requiresNote() && content.note() == null) {
            errors.add(new FieldError("note", "Vui lòng ghi rõ lý do"));
        }
        if (content.documentDate().isAfter(BusinessTime.today(clock))) {
            errors.add(new FieldError("documentDate", "Ngày trên phiếu không được ở tương lai"));
        }
        Supplier supplier = findSupplier(content, errors);
        List<Sku> lineSkus = lockSkus(content.lines(), errors);
        if (!errors.isEmpty()) {
            throw ApiException.fieldErrors(ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.defaultMessage(),
                    errors);
        }
        DocumentCatalogCheck.requireUsable(supplier, lineSkus);

        document.edit(content.reason(), supplier, content.documentDate(), content.note());
        List<StockDocument.LineContent> lines = new ArrayList<>();
        for (int i = 0; i < lineSkus.size(); i++) {
            lines.add(new StockDocument.LineContent(lineSkus.get(i), content.lines().get(i).quantity().intValueExact()));
        }
        document.replaceLines(lines);
    }

    /** Nhà cung cấp có khi và chỉ khi là phiếu nhập từ nhà cung cấp (FR-014). */
    private Supplier findSupplier(Content content, List<FieldError> errors) {
        if (content.reason() != DocumentReason.SUPPLIER) {
            if (content.supplierId() != null) {
                errors.add(new FieldError("supplierId", "Loại phiếu này không có nhà cung cấp"));
            }
            return null;
        }
        if (content.supplierId() == null) {
            errors.add(new FieldError("supplierId", "Vui lòng chọn nhà cung cấp"));
            return null;
        }
        Supplier supplier = suppliers.findById(content.supplierId()).orElse(null);
        if (supplier == null) {
            errors.add(new FieldError("supplierId", "Nhà cung cấp không tồn tại"));
        }
        return supplier;
    }

    /**
     * SKU của từng dòng theo thứ tự gửi lên. Giữ khóa chia sẻ trên các SKU tới hết transaction, để không ai đổi mã
     * hay xóa SKU trong lúc nó đang được đưa lên phiếu (research R8).
     */
    private List<Sku> lockSkus(List<DocumentLineRequest> lines, List<FieldError> errors) {
        if (lines.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = lines.stream().map(DocumentLineRequest::skuId).collect(Collectors.toSet());
        skus.lockForShare(ids);
        Map<Long, Sku> found = skus.findWithProductByIdIn(ids).stream()
                .collect(Collectors.toMap(Sku::getId, Function.identity()));
        List<Sku> result = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < lines.size(); i++) {
            Long skuId = lines.get(i).skuId();
            Sku sku = found.get(skuId);
            if (sku == null) {
                errors.add(new FieldError("lines[" + i + "].skuId", "SKU không tồn tại"));
            } else if (!seen.add(skuId)) {
                errors.add(new FieldError("lines[" + i + "].skuId", sku.getCode() + " đã có ở dòng khác"));
            }
            result.add(sku);
        }
        return result;
    }

    private static Specification<StockDocument> toSpecification(DocumentFilter filter) {
        Specification<StockDocument> spec = (root, query, cb) -> cb.conjunction();
        if (filter.kind() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("kind"), filter.kind()));
        }
        return spec;
    }
}
