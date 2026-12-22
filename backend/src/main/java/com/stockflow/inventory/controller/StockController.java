package com.stockflow.inventory.controller;

import com.stockflow.common.api.PageResponse;
import com.stockflow.inventory.dto.StockView;
import com.stockflow.inventory.service.StockQueryService;
import com.stockflow.inventory.service.StockQueryService.StockFilter;
import com.stockflow.security.Caller;
import java.util.List;
import java.util.function.Function;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** /api/stock (contracts/stock-documents-api.md "Tồn kho và thẻ kho"). Chỉ có đọc: không có đường sửa tồn kho (FR-030). */
@RestController
@RequestMapping("/api/stock")
public class StockController {

    private final StockQueryService service;

    public StockController(StockQueryService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<StockView> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(name = "skuId", required = false) List<Long> skuIds,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.list(Caller.from(jwt), new StockFilter(q, warehouseId, skuIds), page, size),
                Function.identity());
    }
}
