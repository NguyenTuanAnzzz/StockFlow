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
import com.stockflow.inventory.dto.DocumentLineRequest;
import com.stockflow.inventory.repository.StockDocumentRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Đánh số và ghi nội dung phiếu nháp, dùng chung cho phiếu thường và phiếu bù. Gọi trong transaction của service. */
@Component
class DocumentDraftWriter {

    private final StockDocumentRepository documents;
    private final SkuRepository skus;
    private final SupplierRepository suppliers;
    private final Clock clock;

    DocumentDraftWriter(StockDocumentRepository documents, SkuRepository skus, SupplierRepository suppliers,
            Clock clock) {
        this.documents = documents;
        this.skus = skus;
        this.suppliers = suppliers;
        this.clock = clock;
    }

    /** Phần người dùng nhập, giống nhau khi tạo và khi sửa. */
    record Content(DocumentReason reason, Long supplierId, LocalDate documentDate, String note,
            List<DocumentLineRequest> lines) {
    }

    /** Phiếu nhập và phiếu xuất đánh số riêng: PN-000001, PX-000001. */
    String nextCode(DocumentKind kind) {
        return switch (kind) {
            case RECEIPT -> "PN-%06d".formatted(documents.nextReceiptNumber());
            case ISSUE -> "PX-%06d".formatted(documents.nextIssueNumber());
        };
    }

    /** Kiểm quy tắc lưu (contract "Quy tắc khi lưu"), gom hết lỗi rồi mới báo, sau đó ghi vào phiếu. */
    void apply(StockDocument document, Content content) {
        List<FieldError> errors = new ArrayList<>();
        if (!reasonFits(document, content.reason())) {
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
        if (document.isCompensation()) {
            requireOnOriginal(document.getCompensates(), lineSkus, errors);
        }
        if (!errors.isEmpty()) {
            throw ApiException.fieldErrors(ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.defaultMessage(),
                    errors);
        }
        if (!document.isCompensation()) {
            DocumentCatalogCheck.requireUsable(supplier, lineSkus);
        }

        document.edit(content.reason(), supplier, content.documentDate(), content.note());
        List<StockDocument.LineContent> lines = new ArrayList<>();
        for (int i = 0; i < lineSkus.size(); i++) {
            lines.add(new StockDocument.LineContent(lineSkus.get(i), content.lines().get(i).quantity().intValueExact()));
        }
        document.replaceLines(lines);
    }

    /** Phiếu bù luôn giữ COMPENSATION; phiếu thường thì không bao giờ được chọn nó (FR-025). */
    private static boolean reasonFits(StockDocument document, DocumentReason reason) {
        return document.isCompensation() ? reason == DocumentReason.COMPENSATION
                : reason.selectableByStaff() && reason.allowedFor(document.getKind());
    }

    /** Phiếu bù chỉ sửa được những gì phiếu gốc đã ghi (FR-026). SKU không tồn tại đã báo lỗi trước đó. */
    private static void requireOnOriginal(StockDocument original, List<Sku> lineSkus, List<FieldError> errors) {
        Set<Long> allowed = original.getLines().stream().map(line -> line.getSku().getId())
                .collect(Collectors.toSet());
        for (int i = 0; i < lineSkus.size(); i++) {
            Sku sku = lineSkus.get(i);
            if (sku != null && !allowed.contains(sku.getId())) {
                errors.add(new FieldError("lines[" + i + "].skuId",
                        sku.getCode() + " không có trên phiếu " + original.getCode()));
            }
        }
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
}
