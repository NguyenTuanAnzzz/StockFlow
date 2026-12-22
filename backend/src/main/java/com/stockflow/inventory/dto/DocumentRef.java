package com.stockflow.inventory.dto;

import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentStatus;
import com.stockflow.inventory.domain.StockDocument;

/** Phiếu được nhắc tới từ chỗ khác: phiếu gốc, phiếu bù, thẻ kho. */
public record DocumentRef(Long id, String code, DocumentKind kind, DocumentStatus status) {

    public static DocumentRef of(StockDocument document) {
        return document == null ? null
                : new DocumentRef(document.getId(), document.getCode(), document.getKind(), document.getStatus());
    }
}
