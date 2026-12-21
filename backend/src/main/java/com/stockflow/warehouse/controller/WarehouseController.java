package com.stockflow.warehouse.controller;

import com.stockflow.common.api.PageResponse;
import com.stockflow.warehouse.domain.WarehouseStatus;
import com.stockflow.warehouse.dto.WarehouseView;
import com.stockflow.warehouse.service.WarehouseService;
import com.stockflow.warehouse.service.WarehouseService.WarehouseFilter;
import java.util.function.Function;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * /api/warehouses (contracts/warehouse-catalog-api.md "Kho"): mọi vai trò đã đăng nhập.
 * US2 thêm phạm vi: Quản lý kho và Nhân viên kho chỉ thấy kho được phân.
 */
@RestController
@RequestMapping("/api/warehouses")
public class WarehouseController {

    private final WarehouseService service;

    public WarehouseController(WarehouseService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<WarehouseView> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) WarehouseStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.list(new WarehouseFilter(q, status), page, size), Function.identity());
    }

    @GetMapping("/{id}")
    public WarehouseView get(@PathVariable Long id) {
        return service.get(id);
    }
}
