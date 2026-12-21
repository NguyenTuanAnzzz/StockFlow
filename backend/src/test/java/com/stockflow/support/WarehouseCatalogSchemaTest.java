package com.stockflow.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/** T003: ràng buộc ở tầng database của migration V2 (data-model.md tính năng 2). */
class WarehouseCatalogSchemaTest extends IntegrationTestBase {

    /** Mã duy nhất cho mỗi test, vì các test dùng chung một database. */
    private static String uniqueCode(String prefix) {
        String suffix = Long.toString(System.nanoTime(), 36).toUpperCase();
        return prefix + "-" + suffix.substring(Math.max(0, suffix.length() - 8));
    }

    private long insertWarehouse(String code) {
        long admin = adminId();
        return jdbc.queryForObject("""
                insert into warehouse (code, name, address, created_by, created_at, updated_by, updated_at)
                values (?, 'Kho test', 'Địa chỉ test', ?, now(), ?, now()) returning id
                """, Long.class, code, admin, admin);
    }

    private long insertProduct(String name) {
        long admin = adminId();
        return jdbc.queryForObject("""
                insert into product (name, created_by, created_at, updated_by, updated_at)
                values (?, ?, now(), ?, now()) returning id
                """, Long.class, name, admin, admin);
    }

    private long insertSku(long productId, String code, String variant) {
        long admin = adminId();
        return jdbc.queryForObject("""
                insert into sku (product_id, code, variant, unit, created_by, created_at, updated_by, updated_at)
                values (?, ?, ?, 'đôi', ?, now(), ?, now()) returning id
                """, Long.class, productId, code, variant, admin, admin);
    }

    @Test
    void warehouseCodeIsUniqueAndUppercase() {
        String code = uniqueCode("HN");
        insertWarehouse(code);

        assertThatThrownBy(() -> insertWarehouse(code)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertWarehouse(uniqueCode("hn").toLowerCase()))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertWarehouse("A")).isInstanceOf(DataAccessException.class);
    }

    @Test
    void warehouseStatusOnlyAllowsKnownValues() {
        long id = insertWarehouse(uniqueCode("ST"));
        assertThat(jdbc.queryForObject("select status from warehouse where id = ?", String.class, id))
                .isEqualTo("ACTIVE");

        assertThatThrownBy(() -> jdbc.update("update warehouse set status = 'DELETED' where id = ?", id))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void skuCodeIsUniqueAcrossProducts() {
        String code = uniqueCode("RUN");
        insertSku(insertProduct("Sản phẩm A"), code, "Đen, size 42");

        assertThatThrownBy(() -> insertSku(insertProduct("Sản phẩm B"), code, "Trắng"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void assignmentPairIsUnique() {
        long warehouse = insertWarehouse(uniqueCode("AS"));
        long staff = createUser(uniqueEmail("assign"), DEFAULT_PASSWORD, "STAFF");
        String insert = """
                insert into warehouse_assignment (warehouse_id, user_id, assigned_by, assigned_at)
                values (?, ?, ?, now())
                """;
        jdbc.update(insert, warehouse, staff, adminId());

        assertThatThrownBy(() -> jdbc.update(insert, warehouse, staff, adminId()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void skuSearchTextIsLowercaseWithoutAccents() {
        String code = uniqueCode("RUNFAST-DEN");
        long id = insertSku(insertProduct("Giày chạy RunFast"), code, "Đen, size 42");

        assertThat(jdbc.queryForObject("select search_text from sku where id = ?", String.class, id))
                .isEqualTo(code.toLowerCase() + " den, size 42");
    }

    @Test
    void productSearchTextIsLowercaseWithoutAccents() {
        long id = insertProduct("Giày chạy RunFast");

        assertThat(jdbc.queryForObject("select search_text from product where id = ?", String.class, id))
                .isEqualTo("giay chay runfast");
    }

    @Test
    void supplierPhoneDigitsKeepOnlyDigits() {
        long admin = adminId();
        long id = jdbc.queryForObject("""
                insert into supplier (name, phone, created_by, created_at, updated_by, updated_at)
                values ('Công ty Đông Á', '+84 912.345-678', ?, now(), ?, now()) returning id
                """, Long.class, admin, admin);

        assertThat(jdbc.queryForObject("select phone_digits from supplier where id = ?", String.class, id))
                .isEqualTo("84912345678");
        assertThat(jdbc.queryForObject("select search_text from supplier where id = ?", String.class, id))
                .isEqualTo("cong ty dong a");
    }

    @Test
    void versionStartsAtZero() {
        long id = insertWarehouse(uniqueCode("VR"));

        assertThat(jdbc.queryForObject("select version from warehouse where id = ?", Long.class, id)).isZero();
    }
}
