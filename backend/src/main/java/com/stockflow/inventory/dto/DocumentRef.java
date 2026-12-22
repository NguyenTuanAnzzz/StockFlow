package com.stockflow.inventory.dto;

import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentStatus;

/** Phiếu được nhắc tới từ chỗ khác: phiếu gốc, phiếu bù, thẻ kho. */
public record DocumentRef(Long id, String code, DocumentKind kind, DocumentStatus status) {
}
