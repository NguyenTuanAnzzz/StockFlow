package com.stockflow.inventory.domain;

/** Chiều của dòng thẻ kho sinh từ phiếu chuyển: rời kho đi, tới kho đến, hoặc quay về kho đi (research R4). */
public enum TransferLeg {
    OUT,
    IN,
    RETURN
}
