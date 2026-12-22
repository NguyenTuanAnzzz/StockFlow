package com.stockflow.inventory.service;

import com.stockflow.catalog.service.SkuUsageCheck;
import com.stockflow.inventory.repository.StockDocumentRepository;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** SKU có trên phiếu nhập hoặc phiếu xuất, kể cả phiếu nháp và phiếu đã hủy, là "đã có chứng từ" (FR-038). */
@Component
class DocumentSkuUsageCheck implements SkuUsageCheck {

    private final StockDocumentRepository documents;

    DocumentSkuUsageCheck(StockDocumentRepository documents) {
        this.documents = documents;
    }

    @Override
    public boolean isUsed(Long skuId) {
        return !documents.findUsedSkuIds(List.of(skuId)).isEmpty();
    }

    @Override
    public Set<Long> usedAmong(Collection<Long> skuIds) {
        return Set.copyOf(documents.findUsedSkuIds(skuIds));
    }
}
