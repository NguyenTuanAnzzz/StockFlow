package com.stockflow.warehouse.service;

import java.util.List;

/**
 * Điều kiện chặn ngừng hoạt động một kho (FR-003a, research R4). Tính năng 3 (tồn kho, phiếu nháp) và
 * tính năng 4 (hàng đang chuyển) mỗi bên cài một bean. Kho đã được khóa để ghi khi các bean được hỏi.
 */
public interface WarehouseClosingCheck {

    /** Lý do chưa đóng được kho, viết cho người đọc (ví dụ "còn 3 phiếu nháp"); rỗng nếu không vướng. */
    List<String> blockers(Long warehouseId);
}
