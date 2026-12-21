package com.stockflow.warehouse.controller;

import com.stockflow.security.CurrentUser;
import com.stockflow.warehouse.dto.CreateWarehouseRequest;
import com.stockflow.warehouse.dto.UpdateWarehouseRequest;
import com.stockflow.warehouse.dto.WarehouseView;
import com.stockflow.warehouse.service.WarehouseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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

    public AdminWarehouseController(WarehouseService service) {
        this.service = service;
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
}
