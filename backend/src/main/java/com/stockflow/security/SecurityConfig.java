package com.stockflow.security;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Chuỗi bảo mật: stateless, access token Bearer (research R1), chống CSRF riêng cho /api/auth (R15),
 * CORS chỉ cho frontend, mọi lỗi 401/403 theo định dạng chung. Kiểm quyền luôn ở server (FR-021).
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** Đường dẫn danh mục (contracts/warehouse-catalog-api.md): ghi chỉ dành cho MANAGER. */
    static final String[] CATALOG_PATHS = {"/api/products/**", "/api/skus/**", "/api/suppliers/**"};

    /** Phiếu nhập, xuất (contracts/stock-documents-api.md): ghi chỉ dành cho STAFF. */
    static final String DOCUMENT_PATHS = "/api/stock-documents/**";

    /** Phiếu chuyển (contracts/stock-transfers-api.md): ghi chỉ dành cho STAFF. */
    static final String TRANSFER_PATHS = "/api/stock-transfers/**";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthErrorHandlers errorHandlers,
            JsonErrorWriter errorWriter, CookieProperties cookieProperties) throws Exception {
        http
                .headers(headers -> headers.httpStrictTransportSecurity(hsts -> {
                    // T068 (FR-036): COOKIE_SECURE=true nghĩa là đang chạy sau HTTPS. Gửi HSTS cho mọi request vì
                    // TLS thường kết thúc ở reverse proxy, ứng dụng chỉ thấy http. Local thì tắt hẳn.
                    if (cookieProperties.secure()) {
                        hsts.requestMatcher(AnyRequestMatcher.INSTANCE).includeSubDomains(true).maxAgeInSeconds(31_536_000);
                    } else {
                        hsts.disable();
                    }
                }))
                // CsrfFilter mặc định của Spring dựa vào session; dự án dùng CsrfTokenFilter riêng
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, PublicAuthEndpoints.CSRF_PATH).permitAll()
                        .requestMatchers(HttpMethod.POST, PublicAuthEndpoints.POST_PATHS).permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error").permitAll()
                        // Chặn ở tầng filter, trước khi body được đọc và kiểm: người không đủ quyền luôn nhận 403,
                        // không dò được endpoint quản trị qua lỗi 400. @PreAuthorize trên controller là lớp thứ hai.
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Danh mục: mọi vai trò đọc, chỉ Quản lý kho ghi (FR-022, clarify Q1). Cùng lý do chặn ở filter.
                        .requestMatchers(HttpMethod.POST, CATALOG_PATHS).hasRole("MANAGER")
                        .requestMatchers(HttpMethod.PATCH, CATALOG_PATHS).hasRole("MANAGER")
                        .requestMatchers(HttpMethod.DELETE, CATALOG_PATHS).hasRole("MANAGER")
                        // Phiếu: Admin và Quản lý kho chỉ xem (tính năng 3, FR-002)
                        .requestMatchers(HttpMethod.POST, DOCUMENT_PATHS).hasRole("STAFF")
                        .requestMatchers(HttpMethod.PATCH, DOCUMENT_PATHS).hasRole("STAFF")
                        .requestMatchers(HttpMethod.DELETE, DOCUMENT_PATHS).hasRole("STAFF")
                        // Phiếu chuyển: như trên; danh sách kho đến có cả kho không được phân nên chỉ người lập phiếu
                        // thấy (tính năng 4, FR-008, FR-011)
                        .requestMatchers(HttpMethod.POST, TRANSFER_PATHS).hasRole("STAFF")
                        .requestMatchers(HttpMethod.PATCH, TRANSFER_PATHS).hasRole("STAFF")
                        .requestMatchers(HttpMethod.DELETE, TRANSFER_PATHS).hasRole("STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/stock-transfers/destinations").hasRole("STAFF")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(rs -> rs
                        .bearerTokenResolver(bearerTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(errorHandlers)
                        .accessDeniedHandler(errorHandlers))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(errorHandlers)
                        .accessDeniedHandler(errorHandlers))
                .addFilterBefore(new CsrfTokenFilter(errorWriter), BearerTokenAuthenticationFilter.class)
                .addFilterAfter(new PasswordChangeRequiredFilter(errorWriter), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /**
     * Bỏ qua header Authorization ở các endpoint /api/auth/* dùng cookie: access token đã hết hạn mà trình duyệt
     * còn gửi kèm không được làm hỏng lời gọi refresh (lỗi 401 thay vì cấp token mới).
     */
    private static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
        return request -> PublicAuthEndpoints.matches(request) ? null : delegate.resolve(request);
    }

    /** Claim role → quyền ROLE_ADMIN / ROLE_MANAGER / ROLE_STAFF; tên principal là user id (claim sub). */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(AccessTokenService.CLAIM_ROLE);
        authorities.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(properties.allowedOrigin()));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", CsrfTokenFilter.HEADER));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
