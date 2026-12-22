package com.stockflow.inventory.service;

import com.stockflow.catalog.service.SkuUsageCheck;
import com.stockflow.inventory.repository.StockTransferRepository;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** SKU có trên phiếu chuyển ở bất kỳ trạng thái nào là "đã có chứng từ" (FR-031). */
@Component
class TransferSkuUsageCheck implements SkuUsageCheck {

    private final StockTransferRepository transfers;

    TransferSkuUsageCheck(StockTransferRepository transfers) {
        this.transfers = transfers;
    }

    @Override
    public boolean isUsed(Long skuId) {
        return !transfers.findUsedSkuIds(List.of(skuId)).isEmpty();
    }

    @Override
    public Set<Long> usedAmong(Collection<Long> skuIds) {
        return Set.copyOf(transfers.findUsedSkuIds(skuIds));
    }
}
