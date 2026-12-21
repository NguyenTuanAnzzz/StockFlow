package com.stockflow.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import java.util.stream.Stream;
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
    private static final int NO_CONTENT = 204;
    private static final int BAD_REQUEST = 400;
    private static final int UNAUTHENTICATED = 401;
    private static final int FORBIDDEN = 403;

    private long managerId;
    private long staffId;
    private long targetId;
    private long warehouseId;

    @BeforeEach
    void users() {
        managerId = createUser(uniqueEmail("matrix-manager"), DEFAULT_PASSWORD, "MANAGER");
        staffId = createUser(uniqueEmail("matrix-staff"), DEFAULT_PASSWORD, "STAFF");
        targetId = createUser(uniqueEmail("matrix-target"), DEFAULT_PASSWORD, "STAFF");
        String code = "MX-" + Long.toString(System.nanoTime(), 36).toUpperCase();
        warehouseId = jdbc.queryForObject("""
                insert into warehouse (code, name, address, created_by, created_at, updated_by, updated_at)
                values (?, 'Kho ma trận', 'Địa chỉ', ?, now(), ?, now()) returning id
                """, Long.class, code.substring(0, Math.min(code.length(), 20)), adminId(), adminId());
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
                        UNAUTHENTICATED, OK, FORBIDDEN, FORBIDDEN));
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
                .replace("{warehouse}", String.valueOf(warehouseId)));
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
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
