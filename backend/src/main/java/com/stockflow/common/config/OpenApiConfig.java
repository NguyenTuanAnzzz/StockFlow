package com.stockflow.common.config;

import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.CsrfTokenFilter;
import com.stockflow.security.PublicAuthEndpoints;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * T066: tài liệu Swagger tại /swagger-ui.html (constitution IV). Mọi endpoint cần Bearer, trừ các endpoint
 * /api/auth/* xác thực bằng cookie. Bảng mã lỗi sinh từ ErrorCode nên luôn khớp với code.
 */
@Configuration
public class OpenApiConfig {

    static final String BEARER = "bearer-jwt";

    @Bean
    OpenAPI stockflowOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("StockFlow API")
                        .version("1")
                        .description(description()))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Access token 15 phút, lấy từ POST /api/auth/login hoặc /api/auth/refresh")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    /** Bỏ yêu cầu Bearer ở các endpoint xác thực bằng cookie, để Swagger hiển thị đúng. */
    @Bean
    OpenApiCustomizer publicAuthEndpointsHaveNoBearer() {
        List<String> publicPaths = Stream.concat(Stream.of(PublicAuthEndpoints.CSRF_PATH),
                Arrays.stream(PublicAuthEndpoints.POST_PATHS)).toList();
        return openApi -> publicPaths.forEach(path -> {
            var item = openApi.getPaths() == null ? null : openApi.getPaths().get(path);
            if (item != null) {
                item.readOperations().forEach(operation -> operation.setSecurity(List.of()));
            }
        });
    }

    private static String description() {
        String errors = Arrays.stream(ErrorCode.values())
                .map(code -> "| " + code.status().value() + " | `" + code.name() + "` | " + code.defaultMessage() + " |")
                .collect(Collectors.joining("\n"));
        return """
                API của StockFlow. Hợp đồng đầy đủ:

                - Xác thực và phân quyền: `specs/001-auth-rbac/contracts/auth-api.md`
                - Kho và danh mục: `specs/002-warehouse-catalog/contracts/warehouse-catalog-api.md`
                - Nhập kho, xuất kho, thẻ kho: `specs/003-receipts-issues-ledger/contracts/stock-documents-api.md`
                - Chuyển kho: `specs/004-warehouse-transfers/contracts/stock-transfers-api.md`

                Quy ước chung:

                - Access token gửi qua header `Authorization: Bearer ...`.
                - Refresh token nằm trong cookie httpOnly `refresh_token` (Path `/api/auth`), không đọc được từ JS.
                - Mọi `POST /api/auth/*` cần header `%s` trùng với cookie `csrf_token` (lấy từ `GET /api/auth/csrf`).

                Lỗi luôn có dạng `{ code, message, fieldErrors?, retryAfterSeconds? }`:

                | HTTP | code | Thông báo mặc định |
                |---|---|---|
                %s
                """.formatted(CsrfTokenFilter.HEADER, errors);
    }
}
