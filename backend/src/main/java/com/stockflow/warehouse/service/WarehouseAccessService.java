package com.stockflow.warehouse.service;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.Caller;
import com.stockflow.user.domain.Role;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.domain.WarehouseStatus;
import com.stockflow.warehouse.repository.WarehouseAssignmentRepository;
import com.stockflow.warehouse.repository.WarehouseRepository;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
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
        if (!canRead(caller, warehouseId)) {
            throw new ApiException(ErrorCode.FORBIDDEN);
        }
    }

    /** Như {@link #requireReadable}, cho nơi gọi cần câu báo lỗi riêng. */
    @Transactional(readOnly = true)
    public boolean canRead(Caller caller, Long warehouseId) {
        return caller.isAdmin() || assignments.existsByIdWarehouseIdAndIdUserId(warehouseId, caller.id());
    }

    /** Id các kho người gọi được phân. Không dùng cho Admin: Admin thấy mọi kho, xem {@link #seesAllWarehouses}. */
    @Transactional(readOnly = true)
    public List<Long> accessibleWarehouseIds(Caller caller) {
        return assignments.findWarehouseIdsByUserId(caller.id());
    }

    /**
     * Cho thao tác ghi trên kho (phiếu nhập, xuất): đọc được kho, đúng vai trò, và kho đang hoạt động (FR-004).
     * Giữ khóa chia sẻ tới hết transaction của nơi gọi, để kho không bị cho ngừng giữa chừng (tính năng 3, R8).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Warehouse lockOperable(Caller caller, Long warehouseId, Set<Role> allowedRoles) {
        if (!allowedRoles.contains(caller.role())) {
            throw new ApiException(ErrorCode.FORBIDDEN);
        }
        requireReadable(caller, warehouseId);
        Warehouse warehouse = warehouses.lockForShare(warehouseId)
                .orElseThrow(() -> new ApiException(ErrorCode.WAREHOUSE_NOT_FOUND));
        if (!warehouse.isActive()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Kho đã ngừng hoạt động, không nhận phiếu mới");
        }
        return warehouse;
    }

    /**
     * Khóa chia sẻ nhiều kho tới hết transaction của nơi gọi, trả về theo id tăng dần; kho không tồn tại thì bỏ qua.
     * Không kiểm quyền hay trạng thái kho: phiếu chuyển có luật riêng cho từng đầu kho (tính năng 4, R3, R6).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Warehouse> lockForShare(Collection<Long> warehouseIds) {
        return warehouses.lockAllForShare(warehouseIds);
    }

    /** Mọi kho đang hoạt động, sắp theo mã, để chọn kho đến; nơi gọi chỉ được đưa ra mã và tên (tính năng 4, R7). */
    @Transactional(readOnly = true)
    public List<Warehouse> activeWarehouses() {
        return warehouses.findByStatusOrderByCode(WarehouseStatus.ACTIVE);
    }
}
