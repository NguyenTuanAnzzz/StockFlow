package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.catalog.repository.SkuRepository;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.error.ErrorResponse.FieldError;
import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import com.stockflow.inventory.domain.StockDocument;
import com.stockflow.inventory.domain.StockDocumentLine;
import com.stockflow.inventory.dto.DocumentView;
import com.stockflow.inventory.repository.StockDocumentRepository;
import com.stockflow.inventory.repository.StockLedgerRepository;
import com.stockflow.inventory.service.StockPostingService.LockedStock;
import com.stockflow.inventory.service.StockPostingService.Movement;
import com.stockflow.inventory.service.StockPostingService.PostingResult;
import com.stockflow.inventory.service.StockPostingService.Shortage;
import com.stockflow.security.Caller;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Xác nhận phiếu: tồn kho, thẻ kho và trạng thái phiếu cùng đổi, hoặc không gì đổi (FR-020). Thứ tự khóa và kiểm theo
 * research R3; đổi thứ tự có thể gây khóa chéo hoặc kiểm trên số cũ.
 */
@Service
public class DocumentConfirmationService {

    private final StockDocumentRepository documents;
    private final StockLedgerRepository ledger;
    private final SkuRepository skus;
    private final DocumentAccess access;
    private final CompensationService compensation;
    private final StockPostingService posting;
    private final DocumentViews views;

    public DocumentConfirmationService(StockDocumentRepository documents, StockLedgerRepository ledger,
            SkuRepository skus, DocumentAccess access, CompensationService compensation, StockPostingService posting,
            DocumentViews views) {
        this.documents = documents;
        this.ledger = ledger;
        this.skus = skus;
        this.access = access;
        this.compensation = compensation;
        this.posting = posting;
        this.views = views;
    }

    @Transactional
    public DocumentView confirm(Caller caller, Long id, Long version) {
        StockDocument document = access.lockDraft(caller, id, version);
        List<StockDocumentLine> lines = document.getLines();
        if (lines.isEmpty()) {
            throw new ApiException(ErrorCode.DOCUMENT_EMPTY);
        }
        List<Long> skuIds = lines.stream().map(line -> line.getSku().getId()).toList();
        // nạp SKU và sản phẩm của mọi dòng trong một truy vấn, thay vì từng dòng
        skus.findWithProductByIdIn(skuIds);
        if (document.isCompensation()) {
            compensation.requireWithinOriginal(document);
        } else {
            DocumentCatalogCheck.requireUsable(document.getSupplier(),
                    lines.stream().map(StockDocumentLine::getSku).toList());
        }

        boolean receiving = document.getKind() == DocumentKind.RECEIPT;
        LockedStock locked = posting.lock(document.getWarehouse().getId(), skuIds, receiving);
        if (document.getReason() == DocumentReason.OPENING) {
            requireNoHistory(document, skuIds);
        }
        PostingResult result = posting.post(locked, lines.stream()
                .map(line -> new Movement(line.getId(), line.getSku().getId(),
                        receiving ? line.getQuantity() : -line.getQuantity()))
                .toList(), caller.id());
        if (!result.posted()) {
            throw insufficientStock(lines, result.shortages());
        }
        document.confirm(caller.id(), result.confirmedAt());
        return views.detail(documents.saveAndFlush(document));
    }

    /** Nêu mọi SKU thiếu cùng lúc, để Nhân viên sửa phiếu một lần là đủ (FR-018). */
    private static ApiException insufficientStock(List<StockDocumentLine> lines, List<Shortage> shortages) {
        Map<Long, Shortage> bySku = shortages.stream()
                .collect(Collectors.toMap(Shortage::skuId, Function.identity()));
        List<FieldError> errors = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            Sku sku = lines.get(i).getSku();
            Shortage shortage = bySku.get(sku.getId());
            if (shortage != null) {
                errors.add(new FieldError("lines[" + i + "].quantity", "%s: cần %d, còn %d"
                        .formatted(sku.getCode(), shortage.required(), shortage.available())));
            }
        }
        return ApiException.fieldErrors(ErrorCode.INSUFFICIENT_STOCK,
                "Không đủ hàng để xuất " + errors.size() + " SKU", errors);
    }

    /** Chỉ đúng khi đã giữ khóa tồn kho: phiếu cùng SKU chạy song song đã ghi xong thẻ kho (FR-014a, research R6). */
    private void requireNoHistory(StockDocument document, List<Long> skuIds) {
        Set<Long> withHistory = new HashSet<>(ledger.findSkuIdsWithEntries(document.getWarehouse().getId(), skuIds));
        List<FieldError> errors = new ArrayList<>();
        for (int i = 0; i < document.getLines().size(); i++) {
            Sku sku = document.getLines().get(i).getSku();
            if (withHistory.contains(sku.getId())) {
                errors.add(new FieldError("lines[" + i + "].skuId", sku.getCode() + " đã có biến động ở kho này"));
            }
        }
        if (!errors.isEmpty()) {
            throw ApiException.fieldErrors(ErrorCode.OPENING_NOT_FIRST, ErrorCode.OPENING_NOT_FIRST.defaultMessage(),
                    errors);
        }
    }
}
