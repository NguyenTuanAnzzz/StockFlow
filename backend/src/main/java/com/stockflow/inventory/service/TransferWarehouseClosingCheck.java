package com.stockflow.inventory.service;

import com.stockflow.inventory.domain.TransferStatus;
import com.stockflow.inventory.repository.StockTransferRepository;
import com.stockflow.warehouse.service.WarehouseClosingCheck;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Kho đi của phiếu nháp và hai đầu của phiếu đang chuyển chưa ngừng được (FR-030). Kho đến của phiếu nháp thì ngừng được:
 * lúc xác nhận xuất sẽ bị từ chối.
 */
@Component
class TransferWarehouseClosingCheck implements WarehouseClosingCheck {

    private final StockTransferRepository transfers;

    TransferWarehouseClosingCheck(StockTransferRepository transfers) {
        this.transfers = transfers;
    }

    @Override
    public List<String> blockers(Long warehouseId) {
        List<String> blockers = new ArrayList<>();
        long drafts = transfers.countByFromWarehouseIdAndStatus(warehouseId, TransferStatus.DRAFT);
        if (drafts > 0) {
            blockers.add("còn " + drafts + " phiếu chuyển nháp");
        }
        long inTransit = transfers.countInTransit(warehouseId);
        if (inTransit > 0) {
            blockers.add("còn " + inTransit + " phiếu đang chuyển");
        }
        return blockers;
    }
}
