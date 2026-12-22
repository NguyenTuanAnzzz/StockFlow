package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.common.persistence.UserRef;
import com.stockflow.common.persistence.UserRefLookup;
import com.stockflow.inventory.domain.StockTransfer;
import com.stockflow.inventory.domain.StockTransferLine;
import com.stockflow.inventory.domain.TransferStatus;
import com.stockflow.inventory.dto.TransferLineView;
import com.stockflow.inventory.dto.TransferSummary;
import com.stockflow.inventory.dto.TransferView;
import com.stockflow.inventory.dto.WarehouseRef;
import com.stockflow.inventory.repository.StockRepository;
import com.stockflow.inventory.repository.StockTransferRepository;
import com.stockflow.security.Caller;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Đổi phiếu chuyển thành dữ liệu trả về. Tên người, số dòng, tồn kho đều lấy bằng một truy vấn cho cả danh sách. */
@Component
class TransferViews {

    private final StockTransferRepository transfers;
    private final StockRepository stock;
    private final UserRefLookup userRefs;
    private final TransferAccess access;

    TransferViews(StockTransferRepository transfers, StockRepository stock, UserRefLookup userRefs,
            TransferAccess access) {
        this.transfers = transfers;
        this.stock = stock;
        this.userRefs = userRefs;
        this.access = access;
    }

    TransferView detail(Caller caller, StockTransfer t) {
        Map<Long, UserRef> users = users(Stream.of(t.getCreatedBy(), t.getUpdatedBy(), t.getShippedBy(),
                t.getReceivedBy(), t.getReturnedBy(), t.getCancelledBy()));
        boolean draft = t.getStatus() == TransferStatus.DRAFT;
        Map<Long, Long> quantities = draft ? sourceQuantities(t) : Map.of();
        TransferAccess.Steps steps = access.steps(caller, t);
        return new TransferView(t.getId(), t.getCode(), t.getStatus(), WarehouseRef.of(t.getFromWarehouse()),
                WarehouseRef.of(t.getToWarehouse()), t.getDocumentDate(), t.getNote(), t.getReturnReason(),
                t.getLines().stream().map(line -> line(line,
                        draft ? quantities.getOrDefault(line.getSku().getId(), 0L) : null)).toList(),
                steps.ship(), steps.receive(), steps.sendBack(), t.getVersion(),
                UserRefLookup.pick(users, t.getCreatedBy()), t.getCreatedAt(),
                UserRefLookup.pick(users, t.getUpdatedBy()), t.getUpdatedAt(),
                UserRefLookup.pick(users, t.getShippedBy()), t.getShippedAt(),
                UserRefLookup.pick(users, t.getReceivedBy()), t.getReceivedAt(),
                UserRefLookup.pick(users, t.getReturnedBy()), t.getReturnedAt(),
                UserRefLookup.pick(users, t.getCancelledBy()), t.getCancelledAt());
    }

    private Map<Long, Long> sourceQuantities(StockTransfer transfer) {
        List<Long> skuIds = transfer.getLines().stream().map(line -> line.getSku().getId()).toList();
        Map<Long, Long> quantities = new HashMap<>();
        if (!skuIds.isEmpty()) {
            for (Object[] row : stock.findQuantities(transfer.getFromWarehouse().getId(), skuIds)) {
                quantities.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }
        return quantities;
    }

    private static TransferLineView line(StockTransferLine line, Long stockQuantity) {
        Sku sku = line.getSku();
        Integer received = line.getReceivedQuantity();
        return new TransferLineView(sku.getId(), sku.getCode(), sku.getProduct().getName(), sku.getVariant(),
                sku.getUnit(), sku.isUsable(), line.getQuantity(), stockQuantity, received,
                received == null ? null : line.getQuantity() - received, line.getLossReason(), line.getLossNote());
    }

    private record LineTotals(long count, long loss) {
    }

    List<TransferSummary> summaries(Collection<StockTransfer> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, LineTotals> totals = new HashMap<>();
        for (Object[] row : transfers.sumLines(list.stream().map(StockTransfer::getId).toList())) {
            totals.put(((Number) row[0]).longValue(),
                    new LineTotals(((Number) row[1]).longValue(), ((Number) row[2]).longValue()));
        }
        Map<Long, UserRef> users = users(list.stream().map(StockTransfer::getCreatedBy));
        return list.stream().map(t -> {
            LineTotals total = totals.getOrDefault(t.getId(), new LineTotals(0, 0));
            return new TransferSummary(t.getId(), t.getCode(), t.getStatus(), WarehouseRef.of(t.getFromWarehouse()),
                    WarehouseRef.of(t.getToWarehouse()), t.getDocumentDate(), total.count(), total.loss(),
                    UserRefLookup.pick(users, t.getCreatedBy()), t.getCreatedAt(), t.getShippedAt(),
                    t.getReceivedAt());
        }).toList();
    }

    private Map<Long, UserRef> users(Stream<Long> ids) {
        return userRefs.byIds(ids.filter(Objects::nonNull).collect(Collectors.toSet()));
    }
}
