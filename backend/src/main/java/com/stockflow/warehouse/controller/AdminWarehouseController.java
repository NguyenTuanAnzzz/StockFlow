package com.stockflow.warehouse.controller;

import com.stockflow.security.CurrentUser;
import com.stockflow.warehouse.dto.CreateWarehouseRequest;
import com.stockflow.warehouse.dto.UpdateWarehouseRequest;
import com.stockflow.warehouse.dto.WarehouseView;
import com.stockflow.warehouse.service.WarehouseAssignmentService;
import com.stockflow.warehouse.service.WarehouseService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** /api/admin/warehouses (contracts/warehouse-catalog-api.md "Quản trị kho"). Chỉ ADMIN (FR-005); không có xóa kho. */
@RestController
@RequestMapping("/api/admin/warehouses")
@PreAuthorize("hasRole('ADMIN')")
public class AdminWarehouseController {

    private final WarehouseService service;
    private final WarehouseAssignmentService assignments;

    public AdminWarehouseController(WarehouseService service, WarehouseAssignmentService assignments) {
        this.service = service;
        this.assignments = assignments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WarehouseView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateWarehouseRequest request) {
        return service.create(CurrentUser.id(jwt), request);
    }

    @PatchMapping("/{id}")
    public WarehouseView update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody UpdateWarehouseRequest request) {
        return service.update(CurrentUser.id(jwt), id, request);
    }

    @PostMapping("/{id}/deactivate")
    public WarehouseView deactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.deactivate(CurrentUser.id(jwt), id);
    }

    @PostMapping("/{id}/activate")
    public WarehouseView activate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.activate(CurrentUser.id(jwt), id);
    }

    /** Phân người vào kho; đã được phân thì vẫn 204 và không đổi gì (FR-006, FR-008). */
    @PutMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void assign(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable Long userId,
            HttpServletRequest http) {
        assignments.assign(CurrentUser.id(jwt), id, userId, http.getRemoteAddr());
    }

    /** Gỡ người khỏi kho, có hiệu lực ở request kế tiếp của người đó (FR-011). */
    @DeleteMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unassign(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable Long userId,
            HttpServletRequest http) {
        assignments.unassign(CurrentUser.id(jwt), id, userId, http.getRemoteAddr());
    }
}
