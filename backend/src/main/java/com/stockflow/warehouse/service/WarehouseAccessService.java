package com.stockflow.warehouse.service;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.Caller;
import com.stockflow.user.domain.Role;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.repository.WarehouseAssignmentRepository;
import com.stockflow.warehouse.repository.WarehouseRepository;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cửa duy nhất kiểm quyền theo kho (research R1). Không cache: gỡ khỏi kho có hiệu lực ở request kế tiếp (FR-011).
 * Với Quản lý kho và Nhân viên kho, tìm dòng phân công trước rồi mới đọc kho, để "kho không tồn tại" và
 * "kho không được phân" cho cùng một câu trả lời 403 (FR-010, research R2).
 */
@Service
public class WarehouseAccessService {

    private final WarehouseAssignmentRepository assignments;
    private final WarehouseRepository warehouses;

    public WarehouseAccessService(WarehouseAssignmentRepository assignments, WarehouseRepository warehouses) {
        this.assignments = assignments;
        this.warehouses = warehouses;
    }

    public boolean seesAllWarehouses(Caller caller) {
        return caller.isAdmin();
    }

    /** Admin đọc mọi kho (kho không tồn tại thì nơi gọi trả 404); người khác cần được phân. */
    @Transactional(readOnly = true)
    public void requireReadable(Caller caller, Long warehouseId) {
        if (caller.isAdmin()) {
            return;
        }
        if (!assignments.existsByIdWarehouseIdAndIdUserId(warehouseId, caller.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN);
        }
    }

    /** Id các kho người gọi được phân. Không dùng cho Admin: Admin thấy mọi kho, xem {@link #seesAllWarehouses}. */
    @Transactional(readOnly = true)
    public List<Long> accessibleWarehouseIds(Caller caller) {
        return assignments.findWarehouseIdsByUserId(caller.id());
    }

    /**
     * Dành cho tính năng 3 (phiếu nhập, xuất): đọc được kho, đúng vai trò được phép, và kho đang hoạt động (FR-004).
     * Chưa có nơi nào gọi ở tính năng 2.
     */
    @Transactional(readOnly = true)
    public Warehouse requireOperable(Caller caller, Long warehouseId, Set<Role> allowedRoles) {
        requireReadable(caller, warehouseId);
        if (!allowedRoles.contains(caller.role())) {
            throw new ApiException(ErrorCode.FORBIDDEN);
        }
        Warehouse warehouse = warehouses.findById(warehouseId)
                .orElseThrow(() -> new ApiException(ErrorCode.WAREHOUSE_NOT_FOUND));
        if (!warehouse.isActive()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Kho đã ngừng hoạt động, không nhận phiếu mới");
        }
        return warehouse;
    }
}
