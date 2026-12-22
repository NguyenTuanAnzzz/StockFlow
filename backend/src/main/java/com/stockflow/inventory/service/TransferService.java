package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.common.config.BusinessTime;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.error.ErrorResponse.FieldError;
import com.stockflow.inventory.domain.StockTransfer;
import com.stockflow.inventory.domain.StockTransferLine;
import com.stockflow.inventory.domain.TransferStatus;
import com.stockflow.inventory.dto.CreateTransferRequest;
import com.stockflow.inventory.dto.DocumentLineRequest;
import com.stockflow.inventory.dto.TransferSummary;
import com.stockflow.inventory.dto.TransferView;
import com.stockflow.inventory.dto.UpdateTransferRequest;
import com.stockflow.inventory.dto.WarehouseRef;
import com.stockflow.inventory.repository.StockTransferRepository;
import com.stockflow.inventory.service.TransferAccess.DraftToEdit;
import com.stockflow.inventory.service.TransferAccess.LockedWarehouses;
import com.stockflow.security.Caller;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.repository.WarehouseRepository;
import com.stockflow.warehouse.service.WarehouseAccessService;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Đọc, lập, sửa và bỏ phiếu chuyển. Phiếu nháp không ảnh hưởng tồn kho; xác nhận xuất ở TransferShippingService. */
@Service
public class TransferService {

    public static final int MAX_PAGE_SIZE = 100;

    private final StockTransferRepository transfers;
    private final TransferAccess access;
    private final WarehouseAccessService warehouseAccess;
    private final WarehouseRepository warehouses;
    private final LineSkuLoader lineSkuLoader;
    private final TransferViews views;
    private final Clock clock;

    public TransferService(StockTransferRepository transfers, TransferAccess access,
            WarehouseAccessService warehouseAccess, WarehouseRepository warehouses, LineSkuLoader lineSkuLoader,
            TransferViews views, Clock clock) {
        this.transfers = transfers;
        this.access = access;
        this.warehouseAccess = warehouseAccess;
        this.warehouses = warehouses;
        this.lineSkuLoader = lineSkuLoader;
        this.views = views;
        this.clock = clock;
    }

    /**
     * Bộ lọc danh sách; null nghĩa là không lọc theo tiêu chí đó. from, to là ngày trên phiếu, gồm cả hai đầu.
     * hasLoss true là phiếu có dòng nhận thiếu, false cũng là không lọc.
     */
    public record TransferFilter(String q, Long fromWarehouseId, Long toWarehouseId, TransferStatus status,
            LocalDate from, LocalDate to, Boolean hasLoss) {
    }

    /**
     * Mới tạo nhất trước. Phạm vi lọc ngay trong câu truy vấn, nên lọc theo kho không được phân không phải lỗi: chỉ ra
     * những phiếu người gọi vốn xem được (research R6).
     */
    @Transactional(readOnly = true)
    public Page<TransferSummary> list(Caller caller, TransferFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "id"));
        Page<StockTransfer> result = transfers.findAll(access.visibleTo(caller).and(toSpecification(filter)), pageable);
        return new PageImpl<>(views.summaries(result.getContent()), pageable, result.getTotalElements());
    }

    private static Specification<StockTransfer> toSpecification(TransferFilter filter) {
        Specification<StockTransfer> spec = DocumentFilters.<StockTransfer>equal("status", filter.status())
                .and(atWarehouse("fromWarehouse", filter.fromWarehouseId()))
                .and(atWarehouse("toWarehouse", filter.toWarehouseId()))
                .and(DocumentFilters.codeContains(filter.q()))
                .and(DocumentFilters.documentDateBetween(filter.from(), filter.to()));
        return Boolean.TRUE.equals(filter.hasLoss()) ? spec.and(TransferService::hasLoss) : spec;
    }

    private static Specification<StockTransfer> atWarehouse(String end, Long warehouseId) {
        return (root, query, cb) -> warehouseId == null ? cb.conjunction()
                : cb.equal(root.get(end).get("id"), warehouseId);
    }

    /** exists chứ không phải join, để phiếu thiếu nhiều dòng vẫn chỉ hiện một lần. */
    private static Predicate hasLoss(Root<StockTransfer> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        Subquery<Integer> lossLines = query.subquery(Integer.class);
        Root<StockTransferLine> line = lossLines.from(StockTransferLine.class);
        lossLines.select(cb.literal(1)).where(cb.equal(line.get("transfer"), root), cb.isNotNull(line.get("lossReason")));
        return cb.exists(lossLines);
    }

    /**
     * Các kho có trên những phiếu người gọi xem được, sắp theo mã, cho bộ lọc danh sách. Gồm cả kho đã ngừng để tìm phiếu
     * cũ, và không lộ thêm kho nào ngoài các phiếu đó (research R7).
     */
    @Transactional(readOnly = true)
    public List<WarehouseRef> filterWarehouses(Caller caller) {
        Specification<StockTransfer> visible = access.visibleTo(caller);
        Specification<Warehouse> onVisibleTransfers = (root, query, cb) -> cb.or(
                root.get("id").in(endsOf(visible, "fromWarehouse", query, cb)),
                root.get("id").in(endsOf(visible, "toWarehouse", query, cb)));
        return warehouses.findAll(onVisibleTransfers, Sort.by("code")).stream().map(WarehouseRef::of).toList();
    }

    private static Subquery<Long> endsOf(Specification<StockTransfer> visible, String end, CriteriaQuery<?> query,
            CriteriaBuilder cb) {
        Subquery<Long> ids = query.subquery(Long.class);
        Root<StockTransfer> transfer = ids.from(StockTransfer.class);
        return ids.select(transfer.get(end).get("id")).where(visible.toPredicate(transfer, query, cb));
    }

    @Transactional(readOnly = true)
    public TransferView get(Caller caller, Long id) {
        access.requireReadable(caller, id);
        return views.detail(caller, transfers.findWithLinesById(id).orElseThrow());
    }

    /** Mọi kho đang hoạt động, kể cả kho người gọi không được phân, chỉ gồm mã và tên (FR-011, research R7). */
    @Transactional(readOnly = true)
    public List<WarehouseRef> destinations() {
        return warehouseAccess.activeWarehouses().stream().map(WarehouseRef::of).toList();
    }

    @Transactional
    public TransferView create(Caller caller, CreateTransferRequest request) {
        LockedWarehouses warehouses =
                access.lockWarehouses(caller, request.fromWarehouseId(), request.toWarehouseId());
        LocalDate date = request.documentDate() == null ? BusinessTime.today(clock) : request.documentDate();

        StockTransfer transfer = StockTransfer.create("CK-%06d".formatted(transfers.nextTransferNumber()),
                warehouses.from());
        write(transfer, warehouses.to(), date, request.note(), request.lines());
        transfer.markCreated(caller.id(), BusinessTime.now(clock));
        return views.detail(caller, transfers.saveAndFlush(transfer));
    }

    @Transactional
    public TransferView update(Caller caller, Long id, UpdateTransferRequest request) {
        DraftToEdit draft = access.lockDraftToEdit(caller, id, request.version(), request.toWarehouseId());
        write(draft.transfer(), draft.to(), request.documentDate(), request.note(), request.lines());
        // Đổi updated_at cũng làm version tăng khi chỉ có dòng hàng thay đổi
        draft.transfer().markUpdated(caller.id(), BusinessTime.now(clock));
        return views.detail(caller, transfers.saveAndFlush(draft.transfer()));
    }

    /** Phiếu hủy vẫn xem được ở kho đi, chỉ không dùng tiếp được nữa (FR-005, FR-009). */
    @Transactional
    public TransferView cancel(Caller caller, Long id, Long version) {
        StockTransfer transfer = access.lockDraft(caller, id, version);
        transfer.cancel(caller.id(), BusinessTime.now(clock));
        return views.detail(caller, transfers.saveAndFlush(transfer));
    }

    /** Xóa hẳn phiếu nháp cùng các dòng. Số phiếu lấy từ sequence nên không bao giờ dùng lại (FR-002). */
    @Transactional
    public void delete(Caller caller, Long id, Long version) {
        transfers.delete(access.lockDraft(caller, id, version));
    }

    /** Kiểm quy tắc lưu (contract "Quy tắc khi lưu nháp"), gom hết lỗi rồi mới báo, sau đó ghi vào phiếu. */
    private void write(StockTransfer transfer, Warehouse to, LocalDate date, String note,
            List<DocumentLineRequest> lines) {
        List<FieldError> errors = new ArrayList<>();
        if (to == null) {
            errors.add(new FieldError("toWarehouseId", "Kho đến không tồn tại"));
        } else if (to.getId().equals(transfer.getFromWarehouse().getId())) {
            errors.add(new FieldError("toWarehouseId", "Kho đến phải khác kho đi"));
        }
        if (date.isAfter(BusinessTime.today(clock))) {
            errors.add(new FieldError("documentDate", "Ngày trên phiếu không được ở tương lai"));
        }
        List<Sku> lineSkus = lineSkuLoader.lock(lines, errors);
        if (!errors.isEmpty()) {
            throw ApiException.fieldErrors(ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.defaultMessage(),
                    errors);
        }
        requireOpen(to);
        DocumentCatalogCheck.requireUsable(null, lineSkus);

        transfer.edit(to, date, note);
        List<StockTransfer.LineContent> contents = new ArrayList<>();
        for (int i = 0; i < lineSkus.size(); i++) {
            contents.add(new StockTransfer.LineContent(lineSkus.get(i), lines.get(i).quantity().intValueExact()));
        }
        transfer.replaceLines(contents);
    }

    /** Kho đến đã ngừng thì từ chối cả lúc lưu và lúc xuất (FR-015). */
    static void requireOpen(Warehouse destination) {
        if (!destination.isActive()) {
            throw ApiException.fieldError(ErrorCode.WAREHOUSE_INACTIVE, "toWarehouseId",
                    destination.getName() + " đã ngừng hoạt động, hãy chọn kho đến khác");
        }
    }
}
