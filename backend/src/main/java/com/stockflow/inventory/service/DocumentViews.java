package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.common.persistence.UserRef;
import com.stockflow.common.persistence.UserRefLookup;
import com.stockflow.inventory.domain.StockDocument;
import com.stockflow.inventory.domain.StockDocumentLine;
import com.stockflow.inventory.dto.DocumentLineView;
import com.stockflow.inventory.dto.DocumentRef;
import com.stockflow.inventory.dto.DocumentSummary;
import com.stockflow.inventory.dto.DocumentView;
import com.stockflow.inventory.dto.SupplierRef;
import com.stockflow.inventory.dto.WarehouseRef;
import com.stockflow.inventory.repository.StockDocumentRepository;
import com.stockflow.inventory.repository.StockRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Đổi phiếu thành dữ liệu trả về. Tên người, số dòng, tồn hiện tại đều lấy bằng một truy vấn cho cả danh sách. */
@Component
class DocumentViews {

    private final StockDocumentRepository documents;
    private final StockRepository stock;
    private final UserRefLookup userRefs;

    DocumentViews(StockDocumentRepository documents, StockRepository stock, UserRefLookup userRefs) {
        this.documents = documents;
        this.stock = stock;
        this.userRefs = userRefs;
    }

    DocumentView detail(StockDocument d) {
        Set<Long> userIds = new HashSet<>();
        addUsers(userIds, d.getCreatedBy(), d.getUpdatedBy(), d.getConfirmedBy(), d.getCancelledBy());
        Map<Long, UserRef> users = userRefs.byIds(userIds);
        List<Long> skuIds = d.getLines().stream().map(line -> line.getSku().getId()).toList();
        Map<Long, Long> quantities = skuIds.isEmpty() ? Map.of()
                : toMap(stock.findQuantities(d.getWarehouse().getId(), skuIds));
        StockDocument original = d.getCompensates();
        Map<Long, Integer> originalQuantities = original == null ? Map.of() : quantitiesOf(original);
        Map<Long, Long> compensated = toMap(documents.sumCompensated(original == null ? d.getId() : original.getId()));
        return new DocumentView(d.getId(), d.getCode(), d.getKind(), d.getReason(), d.getStatus(),
                WarehouseRef.of(d.getWarehouse()), SupplierRef.of(d.getSupplier()), d.getDocumentDate(), d.getNote(),
                d.getLines().stream().map(line -> line(line, quantities, originalQuantities, compensated)).toList(),
                DocumentRef.of(original), documents.findCompensations(d.getId()), d.getVersion(),
                UserRefLookup.pick(users, d.getCreatedBy()), d.getCreatedAt(),
                UserRefLookup.pick(users, d.getUpdatedBy()), d.getUpdatedAt(),
                UserRefLookup.pick(users, d.getConfirmedBy()), d.getConfirmedAt(),
                UserRefLookup.pick(users, d.getCancelledBy()), d.getCancelledAt());
    }

    private static DocumentLineView line(StockDocumentLine line, Map<Long, Long> quantities,
            Map<Long, Integer> originalQuantities, Map<Long, Long> compensated) {
        Sku sku = line.getSku();
        return new DocumentLineView(sku.getId(), sku.getCode(), sku.getProduct().getName(), sku.getVariant(),
                sku.getUnit(), sku.isUsable(), line.getQuantity(), quantities.getOrDefault(sku.getId(), 0L),
                originalQuantities.get(sku.getId()), compensated.getOrDefault(sku.getId(), 0L));
    }

    private static Map<Long, Integer> quantitiesOf(StockDocument document) {
        return document.getLines().stream()
                .collect(Collectors.toMap(line -> line.getSku().getId(), StockDocumentLine::getQuantity));
    }

    List<DocumentSummary> summaries(List<StockDocument> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> lineCounts = toMap(documents.countLines(list.stream().map(StockDocument::getId).toList()));
        Set<Long> userIds = new HashSet<>();
        list.forEach(d -> addUsers(userIds, d.getCreatedBy(), d.getConfirmedBy()));
        Map<Long, UserRef> users = userRefs.byIds(userIds);
        return list.stream()
                .map(d -> new DocumentSummary(d.getId(), d.getCode(), d.getKind(), d.getReason(), d.getStatus(),
                        WarehouseRef.of(d.getWarehouse()), SupplierRef.of(d.getSupplier()), d.getDocumentDate(),
                        lineCounts.getOrDefault(d.getId(), 0L),
                        UserRefLookup.pick(users, d.getCreatedBy()), d.getCreatedAt(),
                        UserRefLookup.pick(users, d.getConfirmedBy()), d.getConfirmedAt()))
                .toList();
    }

    private static void addUsers(Set<Long> target, Long... userIds) {
        for (Long id : userIds) {
            if (id != null) {
                target.add(id);
            }
        }
    }

    private static Map<Long, Long> toMap(Collection<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return map;
    }
}
