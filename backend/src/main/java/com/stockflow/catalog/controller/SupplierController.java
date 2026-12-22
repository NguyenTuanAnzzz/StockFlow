package com.stockflow.catalog.controller;

import com.stockflow.catalog.domain.CatalogStatus;
import com.stockflow.catalog.dto.CreateSupplierRequest;
import com.stockflow.catalog.dto.SupplierView;
import com.stockflow.catalog.dto.UpdateSupplierRequest;
import com.stockflow.catalog.service.SupplierService;
import com.stockflow.catalog.service.SupplierService.SupplierFilter;
import com.stockflow.common.api.PageResponse;
import com.stockflow.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * /api/suppliers (contracts/warehouse-catalog-api.md "Nhà cung cấp"). Mọi vai trò đọc được; ghi chỉ MANAGER,
 * chặn ở SecurityConfig.CATALOG_PATHS (FR-026). Cố ý không có DELETE (FR-025).
 */
@RestController
@RequestMapping("/api/suppliers")
public class SupplierController {

    private final SupplierService service;

    public SupplierController(SupplierService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<SupplierView> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CatalogStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.list(new SupplierFilter(q, status), page, size), Function.identity());
    }

    @GetMapping("/{id}")
    public SupplierView get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupplierView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateSupplierRequest request) {
        return service.create(CurrentUser.id(jwt), request);
    }

    @PatchMapping("/{id}")
    public SupplierView update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody UpdateSupplierRequest request) {
        return service.update(CurrentUser.id(jwt), id, request);
    }

    @PostMapping("/{id}/deactivate")
    public SupplierView deactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.changeStatus(CurrentUser.id(jwt), id, CatalogStatus.INACTIVE);
    }

    @PostMapping("/{id}/activate")
    public SupplierView activate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.changeStatus(CurrentUser.id(jwt), id, CatalogStatus.ACTIVE);
    }
}
