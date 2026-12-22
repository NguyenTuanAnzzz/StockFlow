package com.stockflow.inventory.service;

import com.stockflow.common.config.BusinessTime;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.persistence.UserRefLookup;
import com.stockflow.inventory.domain.StockTransfer;
import com.stockflow.inventory.domain.TransferStatus;
import com.stockflow.inventory.repository.StockRepository;
import com.stockflow.inventory.repository.StockTransferRepository;
import com.stockflow.inventory.repository.TransferEnds;
import com.stockflow.security.Caller;
import com.stockflow.user.domain.Role;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quyền theo hai đầu kho và khóa phiếu chuyển (research R3, R6). Người của kho đi thấy phiếu ở mọi trạng thái; người của
 * kho đến chỉ thấy từ lúc hàng đã rời kho đi.
 */
@Component
class TransferAccess {

    static final Set<TransferStatus> SEEN_BY_DESTINATION =
            Set.of(TransferStatus.IN_TRANSIT, TransferStatus.RECEIVED, TransferStatus.RETURNED);

    private static final String NOT_AVAILABLE = "Phiếu không tồn tại hoặc bạn không có quyền với phiếu này";

    private final StockTransferRepository transfers;
    private final StockRepository stock;
    private final WarehouseAccessService warehouseAccess;
    private final UserRefLookup userRefs;

    TransferAccess(StockTransferRepository transfers, StockRepository stock, WarehouseAccessService warehouseAccess,
            UserRefLookup userRefs) {
        this.transfers = transfers;
        this.stock = stock;
        this.warehouseAccess = warehouseAccess;
        this.userRefs = userRefs;
    }

    /** Những bước người gọi làm được lúc này, để giao diện hiện đúng nút. */
    record Steps(boolean ship, boolean receive, boolean sendBack) {
    }

    /** Phiếu không có và phiếu không được xem cho cùng một câu trả lời, trừ Admin (FR-010). */
    @Transactional(readOnly = true)
    public TransferEnds requireReadable(Caller caller, Long transferId) {
        return transfers.findEnds(transferId).filter(ends -> canRead(caller, ends))
                .orElseThrow(() -> notAvailable(caller));
    }

    private boolean canRead(Caller caller, TransferEnds ends) {
        return warehouseAccess.canRead(caller, ends.fromWarehouseId())
                || SEEN_BY_DESTINATION.contains(ends.status())
                        && warehouseAccess.canRead(caller, ends.toWarehouseId());
    }

    /** Cùng điều kiện với {@link #requireReadable}, dưới dạng điều kiện của câu truy vấn danh sách. */
    Specification<StockTransfer> visibleTo(Caller caller) {
        if (warehouseAccess.seesAllWarehouses(caller)) {
            return (root, query, cb) -> cb.conjunction();
        }
        List<Long> mine = warehouseAccess.accessibleWarehouseIds(caller);
        if (mine.isEmpty()) {
            return (root, query, cb) -> cb.disjunction();
        }
        return (root, query, cb) -> cb.or(
                root.get("fromWarehouse").get("id").in(mine),
                cb.and(root.get("status").in(SEEN_BY_DESTINATION), root.get("toWarehouse").get("id").in(mine)));
    }

    Steps steps(Caller caller, StockTransfer transfer) {
        TransferStatus status = transfer.getStatus();
        boolean draft = status == TransferStatus.DRAFT;
        boolean inTransit = status == TransferStatus.IN_TRANSIT;
        if (caller.role() != Role.STAFF || !draft && !inTransit) {
            return new Steps(false, false, false);
        }
        boolean atSource = warehouseAccess.canRead(caller, transfer.getFromWarehouse().getId());
        boolean atDestination = inTransit && warehouseAccess.canRead(caller, transfer.getToWarehouse().getId());
        return new Steps(draft && atSource, atDestination, inTransit && atSource);
    }

    /** Hai kho của phiếu sắp lập, đã khóa chia sẻ; to là null nếu kho đến không tồn tại. */
    record LockedWarehouses(Warehouse from, Warehouse to) {
    }

    /** Kho đi phải được phân và đang hoạt động. Kho đến không cần được phân (FR-011), nơi gọi tự kiểm trạng thái. */
    @Transactional(propagation = Propagation.MANDATORY)
    public LockedWarehouses lockWarehouses(Caller caller, Long fromId, Long toId) {
        stock.limitLockWait();
        requireStaffOf(caller, fromId);
        Warehouse from = null;
        Warehouse to = null;
        for (Warehouse warehouse : warehouseAccess.lockForShare(List.of(fromId, toId))) {
            if (warehouse.getId().equals(fromId)) {
                from = warehouse;
            }
            if (warehouse.getId().equals(toId)) {
                to = warehouse;
            }
        }
        if (from == null || !from.isActive()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Kho đã ngừng hoạt động, không nhận phiếu mới");
        }
        return new LockedWarehouses(from, to);
    }

    /**
     * Khóa hai kho rồi khóa phiếu, và chỉ trả về phiếu nháp đúng phiên bản. Kiểm trạng thái trước phiên bản, để người bấm
     * sau biết ai đã xuất thay vì chỉ thấy "dữ liệu đã cũ".
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public StockTransfer lockDraft(Caller caller, Long transferId, Long version) {
        TransferEnds ends = requireReadable(caller, transferId);
        lockWarehouses(caller, ends.fromWarehouseId(), ends.toWarehouseId());
        StockTransfer transfer = lockDraftRow(caller, transferId, version);
        // Kho đến có thể vừa được đổi giữa lúc đọc và lúc khóa phiếu: khi đó kho đang khóa không phải kho đến thật.
        if (!transfer.getToWarehouse().getId().equals(ends.toWarehouseId())) {
            throw new ApiException(ErrorCode.STALE_DATA);
        }
        return transfer;
    }

    /** Phiếu nháp đang sửa và kho đến mới, đã khóa; to là null nếu kho đó không tồn tại. */
    record DraftToEdit(StockTransfer transfer, Warehouse to) {
    }

    /** Như {@link #lockDraft}, nhưng khóa kho đến sắp ghi vào phiếu thay cho kho đến đang ghi trên phiếu. */
    @Transactional(propagation = Propagation.MANDATORY)
    public DraftToEdit lockDraftToEdit(Caller caller, Long transferId, Long version, Long newToId) {
        TransferEnds ends = requireReadable(caller, transferId);
        LockedWarehouses warehouses = lockWarehouses(caller, ends.fromWarehouseId(), newToId);
        return new DraftToEdit(lockDraftRow(caller, transferId, version), warehouses.to());
    }

    private StockTransfer lockDraftRow(Caller caller, Long transferId, Long version) {
        StockTransfer transfer = transfers.lockForUpdate(transferId).orElseThrow(() -> notAvailable(caller));
        if (transfer.getStatus() != TransferStatus.DRAFT) {
            throw notDraft(transfer);
        }
        if (!Objects.equals(transfer.getVersion(), version)) {
            throw new ApiException(ErrorCode.STALE_DATA);
        }
        return transfer;
    }

    /** Kho đến nhận hàng: người gọi phải thuộc kho đến. */
    @Transactional(propagation = Propagation.MANDATORY)
    public StockTransfer lockInTransitForReceiving(Caller caller, Long transferId) {
        TransferEnds ends = requireReadable(caller, transferId);
        StockTransfer transfer = lockInTransit(caller, transferId, ends.toWarehouseId());
        // Lúc đọc phiếu còn nháp, rồi có người đổi kho đến và xuất ngay trước khi khóa được phiếu
        if (!transfer.getToWarehouse().getId().equals(ends.toWarehouseId())) {
            throw new ApiException(ErrorCode.STALE_DATA);
        }
        return transfer;
    }

    /** Kho đi nhận lại hàng: người gọi phải thuộc kho đi. Kho đi không đổi được nên không cần kiểm lại sau khi khóa. */
    @Transactional(propagation = Propagation.MANDATORY)
    public StockTransfer lockInTransitForReturning(Caller caller, Long transferId) {
        TransferEnds ends = requireReadable(caller, transferId);
        return lockInTransit(caller, transferId, ends.fromWarehouseId());
    }

    /**
     * Khóa kho sắp được cộng tồn rồi khóa phiếu, và chỉ trả về phiếu đang chuyển. Không cần phiên bản: phiếu này không sửa
     * được nữa.
     */
    private StockTransfer lockInTransit(Caller caller, Long transferId, Long warehouseId) {
        requireStaffOf(caller, warehouseId);
        stock.limitLockWait();
        warehouseAccess.lockForShare(List.of(warehouseId));
        StockTransfer transfer = transfers.lockForUpdate(transferId).orElseThrow(() -> notAvailable(caller));
        if (transfer.getStatus() != TransferStatus.IN_TRANSIT) {
            throw notInTransit(transfer);
        }
        return transfer;
    }

    private void requireStaffOf(Caller caller, Long warehouseId) {
        if (caller.role() != Role.STAFF || !warehouseAccess.canRead(caller, warehouseId)) {
            throw new ApiException(ErrorCode.FORBIDDEN);
        }
    }

    private static ApiException notAvailable(Caller caller) {
        return caller.isAdmin() ? new ApiException(ErrorCode.DOCUMENT_NOT_FOUND)
                : new ApiException(ErrorCode.FORBIDDEN, NOT_AVAILABLE);
    }

    private ApiException notDraft(StockTransfer transfer) {
        return transfer.getStatus() == TransferStatus.CANCELLED
                ? alreadyDone(ErrorCode.DOCUMENT_NOT_DRAFT, "hủy", transfer.getCancelledBy(), transfer.getCancelledAt())
                : alreadyDone(ErrorCode.DOCUMENT_NOT_DRAFT, "xác nhận xuất", transfer.getShippedBy(),
                        transfer.getShippedAt());
    }

    private ApiException notInTransit(StockTransfer transfer) {
        ErrorCode code = ErrorCode.TRANSFER_NOT_IN_TRANSIT;
        return switch (transfer.getStatus()) {
            case RECEIVED -> alreadyDone(code, "xác nhận nhận", transfer.getReceivedBy(), transfer.getReceivedAt());
            case RETURNED -> alreadyDone(code, "nhận lại về kho đi", transfer.getReturnedBy(),
                    transfer.getReturnedAt());
            case CANCELLED -> alreadyDone(code, "hủy", transfer.getCancelledBy(), transfer.getCancelledAt());
            default -> new ApiException(code, "Phiếu chưa được xác nhận xuất");
        };
    }

    private ApiException alreadyDone(ErrorCode code, String step, Long userId, Instant at) {
        String name = UserRefLookup.pick(userRefs.byIds(List.of(userId)), userId).fullName();
        return new ApiException(code, "Phiếu đã được %s %s lúc %s".formatted(name, step, BusinessTime.display(at)));
    }
}
