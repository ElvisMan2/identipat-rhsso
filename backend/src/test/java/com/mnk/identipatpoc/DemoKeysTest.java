package com.mnk.identipatpoc;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-keys;DB_CLOSE_DELAY=-1",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://rhsso.example.test/auth/realms/test",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://rhsso.example.test/auth/realms/test/certs",
        "seguridad.rhsso.token-uri=https://rhsso.example.test/auth/realms/test/token",
        "seguridad.rhsso.client-id=CLI_appIdentipat",
        "seguridad.rhsso.client-secret=test-rhsso-client-secret",
        "seguridad.rhsso.required-role=ROL_appIdentipat",
        "seguridad.recaptcha.site-key=test-site-key",
        "seguridad.recaptcha.secret-key=test-recaptcha-secret"
})
@AutoConfigureMockMvc
class DemoKeysTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test
    void frontendRoutesArePublicButApiProfileRemainsProtected() throws Exception {
        for (String route : new String[]{"/", "/perfil"}) {
            mvc.perform(get(route)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }
        mvc.perform(get("/api/public/auth/config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.recaptchaSiteKey").value("test-site-key"));
        mvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/profile/password")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = "ROL_appIdentipat")
    void defaultDemoKeysSupportAdminWithoutLocalSecrets() throws Exception {
        var csrf = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        String csrfToken = mapper.readTree(csrf.getResponse().getContentAsString()).get("token").asText();
        var login = mvc.perform(post("/api/auth/admin/login").contentType("application/json")
                        .cookie(csrf.getResponse().getCookie("XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk()).andReturn();
        Cookie token = login.getResponse().getCookie("POC_ADMIN_TOKEN");
        org.assertj.core.api.Assertions.assertThat(token).isNotNull();
        org.assertj.core.api.Assertions.assertThat(token.isHttpOnly()).isTrue();
        org.assertj.core.api.Assertions.assertThat(login.getResponse().getContentAsString())
                .doesNotContain("accessToken");
        mvc.perform(get("/api/profile").cookie(token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    @WithMockUser(authorities = "ROL_appIdentipat")
    void defaultDemoKeysSupportStandardWithoutLocalSecrets() throws Exception {
        var csrf = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        String csrfToken = mapper.readTree(csrf.getResponse().getContentAsString()).get("token").asText();
        var standard = mvc.perform(post("/api/auth/standard/login")
                        .cookie(csrf.getResponse().getCookie("XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken).contentType("application/json")
                        .content("{\"dni\":\"22222222\"}"))
                .andExpect(status().isCreated()).andReturn();
        mvc.perform(get("/api/profile").cookie(standard.getResponse().getCookie("POC_STANDARD_SESSION")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("STANDARD"));
    }
}
