package com.stockflow.warehouse.controller;

import com.stockflow.warehouse.dto.WarehouseView;
import com.stockflow.warehouse.service.WarehouseAssignmentService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/admin/users/{id}/warehouses: Admin xem một người được phân vào những kho nào (FR-012). */
@RestController
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserWarehouseController {

    private final WarehouseAssignmentService assignments;

    public AdminUserWarehouseController(WarehouseAssignmentService assignments) {
        this.assignments = assignments;
    }

    @GetMapping("/api/admin/users/{id}/warehouses")
    public List<WarehouseView> warehousesOf(@PathVariable Long id) {
        return assignments.warehousesOf(id);
    }
}
