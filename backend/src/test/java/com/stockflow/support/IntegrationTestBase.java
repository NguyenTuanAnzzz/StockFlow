package com.stockflow.support;

import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.sql.Timestamp;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Lớp nền cho test tích hợp: một container PostgreSQL 16 dùng chung cho cả bộ test,
 * Flyway chạy migration thật, MockMvc gọi API qua toàn bộ chuỗi bảo mật.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    protected static final String BOOTSTRAP_ADMIN_EMAIL = "admin@test.local";
    protected static final String BOOTSTRAP_ADMIN_PASSWORD = "Admin12345";
    protected static final String DEFAULT_PASSWORD = "Matkhau123";

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    /** Email duy nhất cho mỗi test, vì các test dùng chung một database. */
    protected static String uniqueEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@test.local";
    }

    /** Header X-CSRF-Token và cookie csrf_token cùng một giá trị, đủ để qua CsrfTokenFilter. */
    protected static RequestPostProcessor csrf() {
        return request -> {
            String token = "test-csrf-token";
            request.addHeader("X-CSRF-Token", token);
            Cookie[] existing = request.getCookies();
            Cookie[] cookies = existing == null ? new Cookie[1] : java.util.Arrays.copyOf(existing, existing.length + 1);
            cookies[cookies.length - 1] = new Cookie("csrf_token", token);
            request.setCookies(cookies);
            return request;
        };
    }

    /** Tạo nhanh một người dùng đã đổi mật khẩu (không còn mật khẩu tạm). Trả về id. */
    protected long createUser(String email, String password, String role) {
        return createUser(email, password, role, "ACTIVE", false, null);
    }

    protected long createUser(String email, String password, String role, String status,
            boolean mustChangePassword, Instant tempPasswordExpiresAt) {
        return jdbc.queryForObject("""
                insert into app_user (email, password_hash, full_name, role, status,
                                      must_change_password, temp_password_expires_at)
                values (?, ?, 'Người dùng test', ?, ?, ?, ?) returning id
                """, Long.class, email, passwordEncoder.encode(password), role, status, mustChangePassword,
                tempPasswordExpiresAt == null ? null : Timestamp.from(tempPasswordExpiresAt));
    }

    /** Access token giả lập của Admin đầu tiên (đã đổi mật khẩu), đi qua đủ chuỗi phân quyền. */
    protected org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
            .JwtRequestPostProcessor asAdmin() {
        return asRole(adminId(), "ADMIN");
    }

    protected static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
            .JwtRequestPostProcessor asRole(long userId, String role) {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(j -> j.subject(String.valueOf(userId)).claim("role", role).claim("pwd_change", false))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + role));
    }

    /** Tạo nhanh một kho bằng SQL; mã được cắt còn tối đa 20 ký tự và viết hoa. Trả về id. */
    protected long createWarehouse(String codePrefix) {
        String suffix = Long.toString(System.nanoTime(), 36).toUpperCase();
        String code = (codePrefix + "-" + suffix.substring(Math.max(0, suffix.length() - 8))).toUpperCase();
        return jdbc.queryForObject("""
                insert into warehouse (code, name, address, created_by, created_at, updated_by, updated_at)
                values (?, ?, 'Địa chỉ test', ?, now(), ?, now()) returning id
                """, Long.class, code.substring(0, Math.min(code.length(), 20)), "Kho " + code, adminId(), adminId());
    }

    /** Phân nhanh một người vào kho bằng SQL, bỏ qua API và nhật ký. */
    protected void assignToWarehouse(long warehouseId, long userId) {
        jdbc.update("""
                insert into warehouse_assignment (warehouse_id, user_id, assigned_by, assigned_at)
                values (?, ?, ?, now()) on conflict do nothing
                """, warehouseId, userId, adminId());
    }

    protected long adminId() {
        return jdbc.queryForObject("select id from app_user where role = 'ADMIN'", Long.class);
    }

    protected static String loginJson(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }
}
