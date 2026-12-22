package com.stockflow.inventory.service;

import com.stockflow.inventory.domain.DocumentStatus;
import com.stockflow.inventory.repository.StockDocumentRepository;
import com.stockflow.inventory.repository.StockRepository;
import com.stockflow.warehouse.service.WarehouseClosingCheck;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Kho còn hàng hoặc còn phiếu nháp thì chưa cho ngừng hoạt động (FR-037). WarehouseService đã khóa kho trước khi hỏi. */
@Component
class StockWarehouseClosingCheck implements WarehouseClosingCheck {

    private final StockRepository stock;
    private final StockDocumentRepository documents;

    StockWarehouseClosingCheck(StockRepository stock, StockDocumentRepository documents) {
        this.stock = stock;
        this.documents = documents;
    }

    @Override
    public List<String> blockers(Long warehouseId) {
        List<String> blockers = new ArrayList<>();
        long skusInStock = stock.countInStock(warehouseId);
        if (skusInStock > 0) {
            blockers.add("còn tồn kho ở " + skusInStock + " SKU");
        }
        long drafts = documents.countByWarehouseIdAndStatus(warehouseId, DocumentStatus.DRAFT);
        if (drafts > 0) {
            blockers.add("còn " + drafts + " phiếu nháp");
        }
        return blockers;
    }
}
