package com.stockflow.catalog.controller;

import com.stockflow.catalog.domain.CatalogStatus;
import com.stockflow.catalog.dto.SkuView;
import com.stockflow.catalog.dto.UpdateSkuRequest;
import com.stockflow.catalog.service.SkuService;
import com.stockflow.catalog.service.SkuService.SkuFilter;
import com.stockflow.common.api.PageResponse;
import com.stockflow.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * /api/skus (contracts/warehouse-catalog-api.md "Sản phẩm và SKU"). Tạo SKU nằm ở POST /api/products/{id}/skus.
 * Mọi vai trò đọc được; ghi chỉ MANAGER, chặn ở SecurityConfig.CATALOG_PATHS (FR-022).
 */
@RestController
@RequestMapping("/api/skus")
public class SkuController {

    private final SkuService service;

    public SkuController(SkuService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<SkuView> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CatalogStatus status,
            @RequestParam(required = false) Boolean usable,
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.list(new SkuFilter(q, status, usable, productId), page, size),
                Function.identity());
    }

    @GetMapping("/{id}")
    public SkuView get(@PathVariable Long id) {
        return service.get(id);
    }

    @PatchMapping("/{id}")
    public SkuView update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody UpdateSkuRequest request) {
        return service.update(CurrentUser.id(jwt), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @PostMapping("/{id}/deactivate")
    public SkuView deactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.changeStatus(CurrentUser.id(jwt), id, CatalogStatus.INACTIVE);
    }

    @PostMapping("/{id}/activate")
    public SkuView activate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.changeStatus(CurrentUser.id(jwt), id, CatalogStatus.ACTIVE);
    }
}
