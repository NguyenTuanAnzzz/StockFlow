package com.stockflow.common.error;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Controller chỉ có trong test, để kiểm cách đổi lỗi database thành mã lỗi 409 (T004). */
@RestController
class ConflictProbeController {

    private final JdbcTemplate jdbc;

    ConflictProbeController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostMapping("/api/test/conflict/stale")
    void stale() {
        throw new ObjectOptimisticLockingFailureException("Warehouse", 1L);
    }

    /** Chèn hai kho cùng mã: lần hai vi phạm ràng buộc unique của mã kho. */
    @PostMapping("/api/test/conflict/warehouse-code/{code}")
    void duplicateWarehouseCode(@PathVariable String code) {
        long admin = adminId();
        String insert = """
                insert into warehouse (code, name, address, created_by, created_at, updated_by, updated_at)
                values (?, 'Kho', 'Địa chỉ', ?, now(), ?, now())
                """;
        jdbc.update(insert, code, admin, admin);
        jdbc.update(insert, code, admin, admin);
    }

    /** Chèn hai SKU cùng mã: lần hai vi phạm ràng buộc unique của mã SKU. */
    @PostMapping("/api/test/conflict/sku-code/{code}")
    void duplicateSkuCode(@PathVariable String code) {
        long admin = adminId();
        long product = jdbc.queryForObject("""
                insert into product (name, created_by, created_at, updated_by, updated_at)
                values ('Sản phẩm', ?, now(), ?, now()) returning id
                """, Long.class, admin, admin);
        String insert = """
                insert into sku (product_id, code, variant, unit, created_by, created_at, updated_by, updated_at)
                values (?, ?, 'Biến thể', 'cái', ?, now(), ?, now())
                """;
        jdbc.update(insert, product, code, admin, admin);
        jdbc.update(insert, product, code, admin, admin);
    }

    /** Vi phạm một ràng buộc khác (khóa ngoại): không được đổi thành lỗi trùng mã. */
    @PostMapping("/api/test/conflict/other")
    void otherViolation() {
        jdbc.update("""
                insert into warehouse_assignment (warehouse_id, user_id, assigned_by, assigned_at)
                values (-1, -1, -1, now())
                """);
    }

    private long adminId() {
        return jdbc.queryForObject("select id from app_user where role = 'ADMIN'", Long.class);
    }
}
