package com.stockflow.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import com.stockflow.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * T068 (FR-036): khi deploy HTTPS (COOKIE_SECURE=true) mọi phản hồi có HSTS, kể cả khi TLS kết thúc ở reverse proxy
 * nên request tới ứng dụng là http. Trường hợp chạy local nằm ở {@link NoHstsLocallyTest}.
 */
@TestPropertySource(properties = "stockflow.cookie.secure=true")
class HstsHeaderTest extends IntegrationTestBase {

    @Test
    void everyResponseCarriesHstsBehindHttpsProxy() throws Exception {
        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains"));
        mockMvc.perform(get("/api/me")).andExpect(header().exists("Strict-Transport-Security"));
    }
}
