package com.stockflow.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import com.stockflow.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;

/** T068: chạy local (COOKIE_SECURE=false) không gửi HSTS, để trình duyệt không nhớ ép HTTPS cho localhost. */
class NoHstsLocallyTest extends IntegrationTestBase {

    @Test
    void noHstsEvenOnSecureRequest() throws Exception {
        mockMvc.perform(get("/api/auth/csrf").secure(true))
                .andExpect(header().doesNotExist("Strict-Transport-Security"));
    }
}
