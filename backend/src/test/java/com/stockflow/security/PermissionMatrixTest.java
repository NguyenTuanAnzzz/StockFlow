package com.stockflow.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * T053: ma trận quyền (SC-002, FR-001, FR-021, FR-023), theo data-model.md "Quyền theo vai trò".
 * Mỗi dòng: endpoint × {chưa đăng nhập, ADMIN, MANAGER, STAFF} → mã trả về mong đợi.
 * Story sau thêm endpoint thì thêm dòng vào {@link #matrix()}.
 *
 * Body cố ý để rỗng ({}) ở các endpoint ghi: người không đủ quyền phải nhận 403 trước khi body được kiểm,
 * để không ai dò được endpoint quản trị qua lỗi 400.
 */
class PermissionMatrixTest extends IntegrationTestBase {

    private static final int OK = 200;
    private static final int CREATED = 201;
    private static final int NO_CONTENT = 204;
    private static final int BAD_REQUEST = 400;
    private static final int UNAUTHENTICATED = 401;
    private static final int FORBIDDEN = 403;

    private long managerId;
    private long staffId;
    private long targetId;
    private long warehouseId;
    private long productId;
    private long emptyProductId;
    private long skuId;
    private long supplierId;
    /** Dùng chung cho mọi dòng của bảng, vì không dòng nào làm đổi phiếu. */
    private static Long documentId;
    private static Long transferId;

    @BeforeEach
    void users() {
        managerId = createUser(uniqueEmail("matrix-manager"), DEFAULT_PASSWORD, "MANAGER");
        staffId = createUser(uniqueEmail("matrix-staff"), DEFAULT_PASSWORD, "STAFF");
        targetId = createUser(uniqueEmail("matrix-target"), DEFAULT_PASSWORD, "STAFF");
        String code = "MX-" + Long.toString(System.nanoTime(), 36).toUpperCase();
        // kho riêng, để phiếu nháp này không chặn dòng "ngừng hoạt động kho" bên dưới
        if (documentId == null) {
            documentId = jdbc.queryForObject("""
                    insert into stock_document (code, kind, reason, warehouse_id, document_date,
                            created_by, created_at, updated_by, updated_at)
                    values (?, 'RECEIPT', 'OPENING', ?, current_date, ?, now(), ?, now()) returning id
                    """, Long.class, "T" + System.nanoTime(), createWarehouse("MXD"), staffId, staffId);
        }
        if (transferId == null) {
            transferId = jdbc.queryForObject("""
                    insert into stock_transfer (code, from_warehouse_id, to_warehouse_id, document_date,
                            created_by, created_at, updated_by, updated_at)
                    values (?, ?, ?, current_date, ?, now(), ?, now()) returning id
                    """, Long.class, "T" + System.nanoTime(), createWarehouse("MXD"), createWarehouse("MXD"), staffId,
                    staffId);
        }
        productId = insertProduct("Sản phẩm ma trận");
        emptyProductId = insertProduct("Sản phẩm chưa có SKU");
        skuId = jdbc.queryForObject("""
                insert into sku (product_id, code, variant, unit, created_by, created_at, updated_by, updated_at)
                values (?, ?, 'Đen', 'đôi', ?, now(), ?, now()) returning id
                """, Long.class, productId, uniqueSkuCode(), managerId, managerId);
        supplierId = jdbc.queryForObject("""
                insert into supplier (name, phone, created_by, created_at, updated_by, updated_at)
                values ('Nhà cung cấp ma trận', '0912345678', ?, now(), ?, now()) returning id
                """, Long.class, managerId, managerId);
        warehouseId = jdbc.queryForObject("""
                insert into warehouse (code, name, address, created_by, created_at, updated_by, updated_at)
                values (?, 'Kho ma trận', 'Địa chỉ', ?, now(), ?, now()) returning id
                """, Long.class, code.substring(0, Math.min(code.length(), 20)), adminId(), adminId());
    }

    /** Mỗi dòng ma trận tạo một kho; để lại thì các lớp test đọc danh sách kho theo trang sẽ không thấy kho của mình. */
    @AfterEach
    void removeWarehouse() {
        jdbc.update("delete from warehouse_assignment where warehouse_id = ?", warehouseId);
        jdbc.update("delete from warehouse where id = ?", warehouseId);
    }

    private long insertProduct(String name) {
        return jdbc.queryForObject("""
                insert into product (name, created_by, created_at, updated_by, updated_at)
                values (?, ?, now(), ?, now()) returning id
                """, Long.class, name, managerId, managerId);
    }

    private static String uniqueSkuCode() {
        return "MX-" + Long.toString(System.nanoTime(), 36).toUpperCase();
    }

    static Stream<Arguments> matrix() {
        //                 method            path                                         body  anon             ADMIN        MANAGER    STAFF
        return Stream.of(
                row(HttpMethod.GET, "/api/me", null, UNAUTHENTICATED, OK, OK, OK),
                row(HttpMethod.POST, "/api/me/password", "{}", UNAUTHENTICATED, BAD_REQUEST, BAD_REQUEST, BAD_REQUEST),
                row(HttpMethod.GET, "/api/admin/users", null, UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.GET, "/api/admin/users/{target}", null, UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.POST, "/api/admin/users", "{}", UNAUTHENTICATED, BAD_REQUEST, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.PATCH, "/api/admin/users/{target}/role", "{}",
                        UNAUTHENTICATED, BAD_REQUEST, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.POST, "/api/admin/users/{target}/reset-password", "{}",
                        UNAUTHENTICATED, BAD_REQUEST, FORBIDDEN, FORBIDDEN),
                // US5 (T062): khóa / mở khóa chỉ Admin
                row(HttpMethod.POST, "/api/admin/users/{target}/lock", null, UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.POST, "/api/admin/users/{target}/unlock", null,
                        UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.GET, "/api/admin/security-events", null, UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                // US4 (T059): đăng xuất mở cho mọi người; đăng xuất mọi thiết bị cần đăng nhập
                row(HttpMethod.POST, "/api/auth/logout", null, NO_CONTENT, NO_CONTENT, NO_CONTENT, NO_CONTENT),
                row(HttpMethod.POST, "/api/auth/logout-all", null, UNAUTHENTICATED, NO_CONTENT, NO_CONTENT, NO_CONTENT),
                // Tính năng 2, US1 (T012): chỉ Admin tạo, sửa, đổi trạng thái kho (FR-005)
                row(HttpMethod.POST, "/api/admin/warehouses", "{}", UNAUTHENTICATED, BAD_REQUEST, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.PATCH, "/api/admin/warehouses/{warehouse}", "{}",
                        UNAUTHENTICATED, BAD_REQUEST, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.POST, "/api/admin/warehouses/{warehouse}/deactivate", null,
                        UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.POST, "/api/admin/warehouses/{warehouse}/activate", null,
                        UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.GET, "/api/warehouses", null, UNAUTHENTICATED, OK, OK, OK),
                // US2 (T025): phân, gỡ người và xem kho của một người chỉ Admin; MANAGER, STAFF ở đây
                // không được phân vào kho ma trận nên bị 403 (người được phân: WarehouseScopeTest)
                row(HttpMethod.GET, "/api/warehouses/{warehouse}", null, UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.GET, "/api/warehouses/{warehouse}/members", null,
                        UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.PUT, "/api/admin/warehouses/{warehouse}/members/{target}", null,
                        UNAUTHENTICATED, NO_CONTENT, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.DELETE, "/api/admin/warehouses/{warehouse}/members/{target}", null,
                        UNAUTHENTICATED, NO_CONTENT, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.GET, "/api/admin/users/{target}/warehouses", null,
                        UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                // US3 (T036): danh mục mọi vai trò đọc được, chỉ MANAGER ghi (FR-022)
                row(HttpMethod.GET, "/api/products", null, UNAUTHENTICATED, OK, OK, OK),
                row(HttpMethod.GET, "/api/products/{product}", null, UNAUTHENTICATED, OK, OK, OK),
                row(HttpMethod.GET, "/api/skus", null, UNAUTHENTICATED, OK, OK, OK),
                row(HttpMethod.GET, "/api/skus/{sku}", null, UNAUTHENTICATED, OK, OK, OK),
                managerOnly(HttpMethod.POST, "/api/products", "{\"name\":\"Mới\"}", CREATED),
                managerOnly(HttpMethod.PATCH, "/api/products/{product}", "{\"name\":\"Sửa\",\"version\":0}", OK),
                managerOnly(HttpMethod.DELETE, "/api/products/{emptyProduct}", null, NO_CONTENT),
                managerOnly(HttpMethod.POST, "/api/products/{product}/deactivate", null, OK),
                managerOnly(HttpMethod.POST, "/api/products/{product}/activate", null, OK),
                managerOnly(HttpMethod.POST, "/api/products/{product}/skus",
                        "{\"code\":\"{newCode}\",\"variant\":\"Đỏ\",\"unit\":\"đôi\"}", CREATED),
                managerOnly(HttpMethod.PATCH, "/api/skus/{sku}",
                        "{\"code\":\"{newCode}\",\"variant\":\"Đỏ\",\"unit\":\"đôi\",\"version\":0}", OK),
                managerOnly(HttpMethod.POST, "/api/skus/{sku}/deactivate", null, OK),
                managerOnly(HttpMethod.POST, "/api/skus/{sku}/activate", null, OK),
                managerOnly(HttpMethod.DELETE, "/api/skus/{sku}", null, NO_CONTENT),
                // US4 (T048): nhà cung cấp mọi vai trò đọc được, chỉ MANAGER ghi (FR-026)
                row(HttpMethod.GET, "/api/suppliers", null, UNAUTHENTICATED, OK, OK, OK),
                row(HttpMethod.GET, "/api/suppliers/{supplier}", null, UNAUTHENTICATED, OK, OK, OK),
                managerOnly(HttpMethod.POST, "/api/suppliers", "{\"name\":\"Mới\",\"phone\":\"0912345678\"}", CREATED),
                managerOnly(HttpMethod.PATCH, "/api/suppliers/{supplier}",
                        "{\"name\":\"Sửa\",\"phone\":\"0912345678\",\"version\":0}", OK),
                managerOnly(HttpMethod.POST, "/api/suppliers/{supplier}/deactivate", null, OK),
                managerOnly(HttpMethod.POST, "/api/suppliers/{supplier}/activate", null, OK),
                // Tính năng 3, US1 (T020): mọi vai trò xem phiếu trong phạm vi kho, chỉ STAFF ghi (FR-002).
                // MANAGER, STAFF ở đây không được phân vào kho của phiếu (người được phân: DocumentScopeTest)
                row(HttpMethod.GET, "/api/stock-documents", null, UNAUTHENTICATED, OK, OK, OK),
                row(HttpMethod.GET, "/api/stock-documents/{document}", null,
                        UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.POST, "/api/stock-documents", "{}", UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                row(HttpMethod.PATCH, "/api/stock-documents/{document}", "{}",
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                row(HttpMethod.POST, "/api/stock-documents/{document}/confirm", "{}",
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                // US3 (T032): mọi vai trò xem tồn kho; phạm vi kho kiểm ở StockApiTest
                row(HttpMethod.GET, "/api/stock", null, UNAUTHENTICATED, OK, OK, OK),
                // US4 (T043): MANAGER, STAFF ở đây không được phân vào kho (người được phân: LedgerApiTest)
                row(HttpMethod.GET, "/api/warehouses/{warehouse}/skus/{sku}/ledger", null,
                        UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                // US5 (T048): chỉ STAFF lập phiếu bù
                row(HttpMethod.POST, "/api/stock-documents/{document}/compensations", "{}",
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                // US6 (T054): chỉ STAFF hủy, xóa phiếu nháp
                row(HttpMethod.POST, "/api/stock-documents/{document}/cancel", "{}",
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                row(HttpMethod.DELETE, "/api/stock-documents/{document}", null,
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                // Tính năng 4, US1 (T019): mọi vai trò xem phiếu chuyển trong phạm vi kho, chỉ STAFF ghi và chọn kho đến
                // (FR-008, FR-011; người được phân: TransferScopeTest)
                row(HttpMethod.GET, "/api/stock-transfers", null, UNAUTHENTICATED, OK, OK, OK),
                // Tính năng 4, US4 (T047)
                row(HttpMethod.GET, "/api/stock-transfers/warehouses", null, UNAUTHENTICATED, OK, OK, OK),
                row(HttpMethod.GET, "/api/stock-transfers/{transfer}", null,
                        UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN),
                row(HttpMethod.GET, "/api/stock-transfers/destinations", null,
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, OK),
                row(HttpMethod.POST, "/api/stock-transfers", "{}", UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                row(HttpMethod.POST, "/api/stock-transfers/{transfer}/ship", "{}",
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                // Tính năng 4, US2 (T032): chỉ STAFF nhận hàng
                row(HttpMethod.POST, "/api/stock-transfers/{transfer}/receive", "{}",
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                // Tính năng 4, US6 (T039): chỉ STAFF nhận lại hàng
                row(HttpMethod.POST, "/api/stock-transfers/{transfer}/return", "{}",
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                // Tính năng 4, US5 (T043): chỉ STAFF sửa, hủy, xóa phiếu nháp
                row(HttpMethod.PATCH, "/api/stock-transfers/{transfer}", "{}",
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                row(HttpMethod.POST, "/api/stock-transfers/{transfer}/cancel", "{}",
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST),
                row(HttpMethod.DELETE, "/api/stock-transfers/{transfer}", null,
                        UNAUTHENTICATED, FORBIDDEN, FORBIDDEN, BAD_REQUEST));
    }

    private static Arguments managerOnly(HttpMethod method, String path, String body, int manager) {
        return row(method, path, body, UNAUTHENTICATED, FORBIDDEN, manager, FORBIDDEN);
    }

    private static Arguments row(HttpMethod method, String path, String body, int anonymous, int admin, int manager,
            int staff) {
        return Arguments.of(method, path, body, anonymous, admin, manager, staff);
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("matrix")
    void eachRoleGetsExpectedStatus(HttpMethod method, String path, String body, int anonymous, int admin,
            int manager, int staff) throws Exception {
        expect(method, path, body, null, anonymous);
        expect(method, path, body, asAdmin(), admin);
        expect(method, path, body, asRole(managerId, "MANAGER"), manager);
        expect(method, path, body, asRole(staffId, "STAFF"), staff);
    }

    private void expect(HttpMethod method, String path, String body, RequestPostProcessor who, int expected)
            throws Exception {
        MockHttpServletRequestBuilder req = request(method, path.replace("{target}", String.valueOf(targetId))
                .replace("{warehouse}", String.valueOf(warehouseId))
                .replace("{product}", String.valueOf(productId))
                .replace("{emptyProduct}", String.valueOf(emptyProductId))
                .replace("{sku}", String.valueOf(skuId))
                .replace("{supplier}", String.valueOf(supplierId))
                .replace("{document}", String.valueOf(documentId))
                .replace("{transfer}", String.valueOf(transferId)));
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body.replace("{newCode}", uniqueSkuCode()));
        }
        if (path.startsWith("/api/auth/")) {
            req.with(csrf());
        }
        if (who != null) {
            req.with(who);
        }
        var result = mockMvc.perform(req).andExpect(status().is(expected));
        if (expected == FORBIDDEN) {
            result.andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        if (expected == UNAUTHENTICATED) {
            result.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }
    }

    /** Admin và STAFF nhận 403 trước khi body được kiểm; MANAGER thì nhận 400 cho cùng body rỗng. */
    @ParameterizedTest(name = "{0} {1} body rỗng")
    @MethodSource("catalogWritesWithBody")
    void catalogWriteIsForbiddenBeforeBodyIsChecked(HttpMethod method, String path) throws Exception {
        expect(method, path, "{}", null, UNAUTHENTICATED);
        expect(method, path, "{}", asAdmin(), FORBIDDEN);
        expect(method, path, "{}", asRole(staffId, "STAFF"), FORBIDDEN);
        expect(method, path, "{}", asRole(managerId, "MANAGER"), BAD_REQUEST);
    }

    static Stream<Arguments> catalogWritesWithBody() {
        return Stream.of(
                Arguments.of(HttpMethod.POST, "/api/products"),
                Arguments.of(HttpMethod.PATCH, "/api/products/{product}"),
                Arguments.of(HttpMethod.POST, "/api/products/{product}/skus"),
                Arguments.of(HttpMethod.PATCH, "/api/skus/{sku}"),
                Arguments.of(HttpMethod.POST, "/api/suppliers"),
                Arguments.of(HttpMethod.PATCH, "/api/suppliers/{supplier}"));
    }

    @Test
    void publicEndpointsNeedNoLogin() throws Exception {
        mockMvc.perform(request(HttpMethod.GET, "/api/auth/csrf")).andExpect(status().isOk());
    }

    /** FR-001: không có đăng ký tự do. Không đường nào cho người lạ tạo được tài khoản. */
    @Test
    void thereIsNoSelfRegistration() throws Exception {
        String email = uniqueEmail("selfsignup");
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + DEFAULT_PASSWORD
                + "\",\"fullName\":\"X\",\"role\":\"STAFF\",\"temporaryPassword\":\"" + DEFAULT_PASSWORD + "\"}";
        for (String path : new String[] {"/api/auth/register", "/api/auth/signup", "/api/register", "/api/users",
                "/api/admin/users"}) {
            int status = mockMvc.perform(request(HttpMethod.POST, path).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andReturn().getResponse().getStatus();
            assertThat(status).as(path).isGreaterThanOrEqualTo(400);
        }
        assertThat(jdbc.queryForObject("select count(*) from app_user where email = ?", Integer.class, email))
                .isZero();
    }
}
