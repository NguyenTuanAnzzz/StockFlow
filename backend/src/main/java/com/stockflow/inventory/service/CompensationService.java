package com.stockflow.inventory.service;

import com.stockflow.common.config.BusinessTime;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.error.ErrorResponse.FieldError;
import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import com.stockflow.inventory.domain.DocumentStatus;
import com.stockflow.inventory.domain.StockDocument;
import com.stockflow.inventory.domain.StockDocumentLine;
import com.stockflow.inventory.dto.CreateCompensationRequest;
import com.stockflow.inventory.dto.DocumentView;
import com.stockflow.inventory.repository.StockDocumentRepository;
import com.stockflow.inventory.repository.StockRepository;
import com.stockflow.inventory.service.DocumentDraftWriter.Content;
import com.stockflow.security.Caller;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Phiếu bù: phiếu ngược chiều để sửa một phiếu đã xác nhận (research R5). Sau khi tạo, phiếu bù đi qua các endpoint
 * chung như mọi phiếu khác (FR-027).
 */
@Service
public class CompensationService {

    private final StockDocumentRepository documents;
    private final StockRepository stock;
    private final WarehouseAccessService warehouseAccess;
    private final DocumentAccess access;
    private final DocumentDraftWriter writer;
    private final DocumentViews views;
    private final Clock clock;

    public CompensationService(StockDocumentRepository documents, StockRepository stock,
            WarehouseAccessService warehouseAccess, DocumentAccess access, DocumentDraftWriter writer,
            DocumentViews views, Clock clock) {
        this.documents = documents;
        this.stock = stock;
        this.warehouseAccess = warehouseAccess;
        this.access = access;
        this.writer = writer;
        this.views = views;
        this.clock = clock;
    }

    /** Không cần khóa phiếu gốc: phiếu đã xác nhận không đổi nữa, còn tổng bù chỉ kiểm lúc xác nhận. */
    @Transactional
    public DocumentView create(Caller caller, Long originalId, CreateCompensationRequest request) {
        stock.limitLockWait();
        Long warehouseId = access.requireReadable(caller, originalId);
        Warehouse warehouse = warehouseAccess.lockOperable(caller, warehouseId, DocumentAccess.OPERATORS);
        StockDocument original = documents.findWithLinesById(originalId).orElseThrow();
        requireCompensable(original);

        DocumentKind kind = original.getKind() == DocumentKind.RECEIPT ? DocumentKind.ISSUE : DocumentKind.RECEIPT;
        LocalDate date = request.documentDate() == null ? BusinessTime.today(clock) : request.documentDate();
        StockDocument document = StockDocument.create(writer.nextCode(kind), kind, warehouse, original);
        writer.apply(document, new Content(DocumentReason.COMPENSATION, null, date, request.note(), request.lines()));
        document.markCreated(caller.id(), BusinessTime.now(clock));
        return views.detail(documents.saveAndFlush(document));
    }

    private static void requireCompensable(StockDocument original) {
        if (original.isCompensation()) {
            throw new ApiException(ErrorCode.COMPENSATION_NOT_ALLOWED, "Phiếu bù không thể được bù tiếp");
        }
        if (original.getStatus() != DocumentStatus.CONFIRMED) {
            throw new ApiException(ErrorCode.COMPENSATION_NOT_ALLOWED, "Chỉ bù được phiếu đã xác nhận");
        }
    }

    /**
     * Tổng bù không vượt số lượng gốc (FR-026). Khóa phiếu gốc trước khi cộng, để hai phiếu bù của cùng một phiếu xếp
     * hàng và phiếu sau thấy số của phiếu trước. Không khóa chéo được, vì phiếu gốc không bao giờ là phiếu bù.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireWithinOriginal(StockDocument compensation) {
        StockDocument original = documents.lockForUpdate(compensation.getCompensates().getId()).orElseThrow();
        Map<Long, Long> remaining = new HashMap<>();
        original.getLines().forEach(line -> remaining.put(line.getSku().getId(), (long) line.getQuantity()));
        for (Object[] row : documents.sumCompensated(original.getId())) {
            remaining.merge((Long) row[0], -((Number) row[1]).longValue(), Long::sum);
        }

        List<FieldError> errors = new ArrayList<>();
        List<StockDocumentLine> lines = compensation.getLines();
        for (int i = 0; i < lines.size(); i++) {
            StockDocumentLine line = lines.get(i);
            long left = remaining.getOrDefault(line.getSku().getId(), 0L);
            if (line.getQuantity() > left) {
                errors.add(new FieldError("lines[" + i + "].quantity", "%s: đang bù %d, chỉ còn bù được %d"
                        .formatted(line.getSku().getCode(), line.getQuantity(), left)));
            }
        }
        if (!errors.isEmpty()) {
            throw ApiException.fieldErrors(ErrorCode.COMPENSATION_EXCEEDED,
                    ErrorCode.COMPENSATION_EXCEEDED.defaultMessage(), errors);
        }
    }
}
