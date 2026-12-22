package com.stockflow.inventory.service;

import com.stockflow.common.config.BusinessTime;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.persistence.UserRefLookup;
import com.stockflow.inventory.domain.DocumentStatus;
import com.stockflow.inventory.domain.StockDocument;
import com.stockflow.inventory.repository.StockDocumentRepository;
import com.stockflow.inventory.repository.StockRepository;
import com.stockflow.security.Caller;
import com.stockflow.user.domain.Role;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Kiểm quyền trên phiếu và khóa phiếu nháp, dùng chung cho mọi thao tác với phiếu có sẵn (research R3, R7). */
@Component
class DocumentAccess {

    /** Chỉ Nhân viên kho thao tác phiếu (FR-002). */
    static final Set<Role> OPERATORS = Set.of(Role.STAFF);

    private static final String FORBIDDEN_MESSAGE = "Phiếu không tồn tại hoặc bạn không có quyền với phiếu này";

    private final StockDocumentRepository documents;
    private final StockRepository stock;
    private final WarehouseAccessService warehouseAccess;
    private final UserRefLookup userRefs;

    DocumentAccess(StockDocumentRepository documents, StockRepository stock, WarehouseAccessService warehouseAccess,
            UserRefLookup userRefs) {
        this.documents = documents;
        this.stock = stock;
        this.warehouseAccess = warehouseAccess;
        this.userRefs = userRefs;
    }

    /** Phiếu không có và phiếu ngoài phạm vi cho cùng một câu trả lời, trừ Admin (FR-003). Trả về mã kho của phiếu. */
    @Transactional(readOnly = true)
    public Long requireReadable(Caller caller, Long documentId) {
        Long warehouseId = documents.findWarehouseId(documentId).orElse(null);
        if (warehouseId == null || !warehouseAccess.canRead(caller, warehouseId)) {
            throw notAvailable(caller);
        }
        return warehouseId;
    }

    /**
     * Khóa kho rồi khóa phiếu, và chỉ trả về phiếu nháp đúng phiên bản. Kiểm trạng thái trước phiên bản, để người bấm
     * sau biết ai đã xác nhận thay vì chỉ thấy "dữ liệu đã cũ".
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public StockDocument lockDraft(Caller caller, Long documentId, Long version) {
        stock.limitLockWait();
        Long warehouseId = requireReadable(caller, documentId);
        warehouseAccess.lockOperable(caller, warehouseId, OPERATORS);
        StockDocument document = documents.lockForUpdate(documentId).orElseThrow(() -> notAvailable(caller));
        if (!document.isDraft()) {
            throw notDraft(document);
        }
        if (!Objects.equals(document.getVersion(), version)) {
            throw new ApiException(ErrorCode.STALE_DATA);
        }
        return document;
    }

    private static ApiException notAvailable(Caller caller) {
        return caller.isAdmin() ? new ApiException(ErrorCode.DOCUMENT_NOT_FOUND)
                : new ApiException(ErrorCode.FORBIDDEN, FORBIDDEN_MESSAGE);
    }

    private ApiException notDraft(StockDocument document) {
        boolean confirmed = document.getStatus() == DocumentStatus.CONFIRMED;
        Long userId = confirmed ? document.getConfirmedBy() : document.getCancelledBy();
        Instant at = confirmed ? document.getConfirmedAt() : document.getCancelledAt();
        String name = UserRefLookup.pick(userRefs.byIds(List.of(userId)), userId).fullName();
        return new ApiException(ErrorCode.DOCUMENT_NOT_DRAFT, "Phiếu đã được %s %s lúc %s".formatted(
                name, confirmed ? "xác nhận" : "hủy", BusinessTime.display(at)));
    }
}
