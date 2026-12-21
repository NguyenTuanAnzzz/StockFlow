package com.stockflow.warehouse.service;

import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.service.SecurityEventService;
import com.stockflow.audit.service.SecurityEventService.Entry;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.Caller;
import com.stockflow.user.domain.AppUser;
import com.stockflow.user.domain.Role;
import com.stockflow.user.repository.AppUserRepository;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.domain.WarehouseAssignment;
import com.stockflow.warehouse.domain.WarehouseAssignmentId;
import com.stockflow.warehouse.dto.MemberView;
import com.stockflow.warehouse.dto.WarehouseView;
import com.stockflow.warehouse.repository.WarehouseAssignmentRepository;
import com.stockflow.warehouse.repository.WarehouseRepository;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin phân, gỡ người vào kho (US2, FR-006 đến FR-008, FR-012 đến FR-014; research R8).
 * Phân và gỡ đều idempotent; nhật ký chỉ ghi khi phân công thật sự thay đổi.
 */
@Service
public class WarehouseAssignmentService {

    private final WarehouseAssignmentRepository assignments;
    private final WarehouseRepository warehouses;
    private final AppUserRepository users;
    private final WarehouseAccessService access;
    private final WarehouseService warehouseService;
    private final SecurityEventService securityEvents;
    private final Clock clock;

    public WarehouseAssignmentService(WarehouseAssignmentRepository assignments, WarehouseRepository warehouses,
            AppUserRepository users, WarehouseAccessService access, WarehouseService warehouseService,
            SecurityEventService securityEvents, Clock clock) {
        this.assignments = assignments;
        this.warehouses = warehouses;
        this.users = users;
        this.access = access;
        this.warehouseService = warehouseService;
        this.securityEvents = securityEvents;
        this.clock = clock;
    }

    @Transactional
    public void assign(Long actorId, Long warehouseId, Long userId, String ipAddress) {
        Warehouse warehouse = loadWarehouse(warehouseId);
        AppUser user = loadUser(userId);
        if (user.isAdmin()) {
            throw new ApiException(ErrorCode.ADMIN_PROTECTED);
        }
        if (user.getRole() != Role.MANAGER && user.getRole() != Role.STAFF) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Chỉ phân được Quản lý kho hoặc Nhân viên kho");
        }
        if (assignments.existsByIdWarehouseIdAndIdUserId(warehouseId, userId)) {
            return; // đã được phân: không đổi, không ghi nhật ký (FR-008)
        }
        assignments.save(new WarehouseAssignment(warehouseId, userId, actorId, clock.instant()));
        record(SecurityEventType.WAREHOUSE_ASSIGNED, actorId, user, warehouse, ipAddress);
    }

    @Transactional
    public void unassign(Long actorId, Long warehouseId, Long userId, String ipAddress) {
        Warehouse warehouse = loadWarehouse(warehouseId);
        AppUser user = loadUser(userId);
        WarehouseAssignmentId id = new WarehouseAssignmentId(warehouseId, userId);
        if (!assignments.existsById(id)) {
            return;
        }
        assignments.deleteById(id);
        record(SecurityEventType.WAREHOUSE_UNASSIGNED, actorId, user, warehouse, ipAddress);
    }

    /** Các kho một người được phân, sắp theo mã (FR-012). */
    @Transactional(readOnly = true)
    public List<WarehouseView> warehousesOf(Long userId) {
        loadUser(userId);
        List<Warehouse> list = warehouses.findAllById(assignments.findWarehouseIdsByUserId(userId)).stream()
                .sorted(Comparator.comparing(Warehouse::getCode))
                .toList();
        return warehouseService.toViews(list);
    }

    /** Người được phân trong kho, sắp theo họ tên. Chỉ Admin thấy email, trạng thái, ngày phân (FR-014). */
    @Transactional(readOnly = true)
    public List<MemberView> members(Caller caller, Long warehouseId) {
        access.requireReadable(caller, warehouseId);
        if (caller.isAdmin()) {
            loadWarehouse(warehouseId);
        }
        boolean full = caller.isAdmin();
        return assignments.findMembers(warehouseId).stream()
                .map(m -> new MemberView(m.getUserId(), m.getFullName(), m.getRole(),
                        full ? m.getEmail() : null, full ? m.getStatus() : null, full ? m.getAssignedAt() : null))
                .toList();
    }

    private void record(SecurityEventType type, Long actorId, AppUser user, Warehouse warehouse, String ipAddress) {
        securityEvents.record(Entry.of(type).actor(actorId).target(user.getId()).targetEmail(user.getEmail())
                .ip(ipAddress).detail(warehouse.getCode()));
    }

    private Warehouse loadWarehouse(Long id) {
        return warehouses.findById(id).orElseThrow(() -> new ApiException(ErrorCode.WAREHOUSE_NOT_FOUND));
    }

    private AppUser loadUser(Long id) {
        return users.findById(id).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
    }
}
