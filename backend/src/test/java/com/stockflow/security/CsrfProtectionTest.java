package com.stockflow.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.support.IntegrationTestBase;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

/** T010: chống CSRF cho endpoint dùng cookie (FR-032, research R15). */
class CsrfProtectionTest extends IntegrationTestBase {

    @Autowired
    ObjectMapper objectMapper;

    private String fetchCsrf(MvcResult[] holder) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        holder[0] = result;
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("csrfToken").asText();
    }

    @Test
    void csrfEndpointReturnsTokenInBodyAndHttpOnlyCookie() throws Exception {
        MvcResult[] holder = new MvcResult[1];
        String token = fetchCsrf(holder);

        assertThat(token).hasSizeGreaterThanOrEqualTo(32);
        String setCookie = holder[0].getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie)
                .startsWith("csrf_token=" + token)
                .contains("HttpOnly")
                .contains("Path=/api/auth")
                .contains("SameSite=Lax");
    }

    @Test
    void authPostWithoutHeaderIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .cookie(new Cookie("csrf_token", "abc"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void authPostWithoutCookieIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/refresh").header("X-CSRF-Token", "abc"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void authPostWithMismatchedHeaderIsRejected() throws Exception {
        String token = fetchCsrf(new MvcResult[1]);

        mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("csrf_token", token))
                        .header("X-CSRF-Token", token + "x"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void authPostWithMatchingTokenPassesCsrfCheck() throws Exception {
        String token = fetchCsrf(new MvcResult[1]);

        MvcResult result = mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("csrf_token", token))
                        .header("X-CSRF-Token", token))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("CSRF_INVALID");
    }

    @Test
    void nonAuthEndpointsAreNotCsrfChecked() throws Exception {
        mockMvc.perform(post("/api/test/validation")
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@test.local\",\"name\":\"A\"}"))
                .andExpect(status().isOk());
    }
}
