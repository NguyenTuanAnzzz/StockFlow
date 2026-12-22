package com.stockflow.catalog.controller;

import com.stockflow.catalog.domain.CatalogStatus;
import com.stockflow.catalog.dto.CreateProductRequest;
import com.stockflow.catalog.dto.CreateSkuRequest;
import com.stockflow.catalog.dto.ProductView;
import com.stockflow.catalog.dto.SkuView;
import com.stockflow.catalog.dto.UpdateProductRequest;
import com.stockflow.catalog.service.ProductService;
import com.stockflow.catalog.service.ProductService.ProductFilter;
import com.stockflow.catalog.service.SkuService;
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
 * /api/products (contracts/warehouse-catalog-api.md "Sản phẩm và SKU"). Mọi vai trò đọc được; ghi chỉ MANAGER,
 * chặn ở SecurityConfig.CATALOG_PATHS trước khi body được kiểm (FR-022).
 */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService service;
    private final SkuService skuService;

    public ProductController(ProductService service, SkuService skuService) {
        this.service = service;
        this.skuService = skuService;
    }

    @GetMapping
    public PageResponse<ProductView> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CatalogStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.list(new ProductFilter(q, status), page, size), Function.identity());
    }

    @GetMapping("/{id}")
    public ProductView get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateProductRequest request) {
        return service.create(CurrentUser.id(jwt), request);
    }

    @PatchMapping("/{id}")
    public ProductView update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody UpdateProductRequest request) {
        return service.update(CurrentUser.id(jwt), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @PostMapping("/{id}/deactivate")
    public ProductView deactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.changeStatus(CurrentUser.id(jwt), id, CatalogStatus.INACTIVE);
    }

    @PostMapping("/{id}/activate")
    public ProductView activate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.changeStatus(CurrentUser.id(jwt), id, CatalogStatus.ACTIVE);
    }

    @PostMapping("/{id}/skus")
    @ResponseStatus(HttpStatus.CREATED)
    public SkuView addSku(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody CreateSkuRequest request) {
        return skuService.create(CurrentUser.id(jwt), id, request);
    }
}
