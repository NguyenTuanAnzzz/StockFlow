package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import com.stockflow.inventory.domain.DocumentStatus;
import com.stockflow.inventory.domain.TransferLeg;
import java.time.Instant;

/**
 * Một dòng thẻ kho ghép với phiếu gốc, đọc bằng một truy vấn. Dòng từ phiếu nhập, xuất thì các trường document có giá trị;
 * dòng từ phiếu chuyển thì các trường transfer và otherWarehouse có giá trị; nhóm còn lại là null.
 */
public record LedgerRow(Long id, int change, long balanceAfter, Long documentId, String documentCode,
        DocumentKind kind, DocumentStatus status, DocumentReason reason, Long transferId, String transferCode,
        TransferLeg leg, Long otherWarehouseId, String otherWarehouseCode, String otherWarehouseName,
        Long confirmedBy, Instant confirmedAt) {
}
