package com.stockflow.warehouse.controller;

import com.stockflow.common.api.PageResponse;
import com.stockflow.security.Caller;
import com.stockflow.warehouse.dto.MemberView;
import com.stockflow.warehouse.domain.WarehouseStatus;
import com.stockflow.warehouse.dto.WarehouseView;
import com.stockflow.warehouse.service.WarehouseAssignmentService;
import com.stockflow.warehouse.service.WarehouseService;
import com.stockflow.warehouse.service.WarehouseService.WarehouseFilter;
import java.util.List;
import java.util.function.Function;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * /api/warehouses (contracts/warehouse-catalog-api.md "Kho"): mọi vai trò đã đăng nhập.
 * Quản lý kho và Nhân viên kho chỉ thấy kho được phân; kho khác hoặc không tồn tại trả 403 (research R1, R2).
 */
@RestController
@RequestMapping("/api/warehouses")
public class WarehouseController {

    private final WarehouseService service;
    private final WarehouseAssignmentService assignments;

    public WarehouseController(WarehouseService service, WarehouseAssignmentService assignments) {
        this.service = service;
        this.assignments = assignments;
    }

    @GetMapping
    public PageResponse<WarehouseView> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) WarehouseStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.list(Caller.from(jwt), new WarehouseFilter(q, status), page, size), Function.identity());
    }

    @GetMapping("/{id}")
    public WarehouseView get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.get(Caller.from(jwt), id);
    }

    @GetMapping("/{id}/members")
    public List<MemberView> members(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return assignments.members(Caller.from(jwt), id);
    }
}
