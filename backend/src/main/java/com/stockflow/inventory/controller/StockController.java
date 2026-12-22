package com.stockflow.inventory.controller;

import com.stockflow.common.api.PageResponse;
import com.stockflow.inventory.dto.LedgerView;
import com.stockflow.inventory.dto.StockView;
import com.stockflow.inventory.service.StockQueryService;
import com.stockflow.inventory.service.StockQueryService.StockFilter;
import com.stockflow.security.Caller;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Tồn kho và thẻ kho (contracts/stock-documents-api.md). Chỉ có đọc: không có đường sửa nào (FR-030, FR-032). */
@RestController
@RequestMapping("/api")
public class StockController {

    private final StockQueryService service;

    public StockController(StockQueryService service) {
        this.service = service;
    }

    @GetMapping("/stock")
    public PageResponse<StockView> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(name = "skuId", required = false) List<Long> skuIds,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.list(Caller.from(jwt), new StockFilter(q, warehouseId, skuIds), page, size),
                Function.identity());
    }

    @GetMapping("/warehouses/{warehouseId}/skus/{skuId}/ledger")
    public LedgerView ledger(@AuthenticationPrincipal Jwt jwt, @PathVariable Long warehouseId,
            @PathVariable Long skuId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.ledger(Caller.from(jwt), warehouseId, skuId, from, to, page, size);
    }
}
