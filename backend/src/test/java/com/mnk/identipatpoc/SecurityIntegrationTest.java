package com.mnk.identipatpoc;

import com.mnk.identipatpoc.auth.RecaptchaService;
import com.mnk.identipatpoc.auth.RhssoTokenService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:security-integration;DB_CLOSE_DELAY=-1",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://rhsso.example.test/auth/realms/test",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://rhsso.example.test/auth/realms/test/certs",
        "seguridad.rhsso.token-uri=https://rhsso.example.test/auth/realms/test/token",
        "seguridad.rhsso.client-id=CLI_appIdentipat",
        "seguridad.rhsso.client-secret=test-rhsso-client-secret",
        "seguridad.rhsso.required-role=ROL_appIdentipat",
        "seguridad.recaptcha.site-key=test-site-key",
        "seguridad.recaptcha.secret-key=test-recaptcha-secret",
        "app.cookie-secure=true"
})
@AutoConfigureMockMvc
class SecurityIntegrationTest {
    @Autowired MockMvc mvc;
    @MockBean JwtDecoder jwtDecoder;
    @MockBean RecaptchaService recaptcha;
    @MockBean RhssoTokenService rhsso;

    @BeforeEach
    void configureMocks() {
        when(jwtDecoder.decode("client-role-token")).thenReturn(jwt("client-role-token",
                Map.of("resource_access", Map.of("CLI_appIdentipat",
                        Map.of("roles", List.of("ROL_appIdentipat"))))));
        when(jwtDecoder.decode("realm-role-token")).thenReturn(jwt("realm-role-token",
                Map.of("realm_access", Map.of("roles", List.of("ROL_appIdentipat")))));
        when(jwtDecoder.decode("wrong-client-token")).thenReturn(jwt("wrong-client-token",
                Map.of("resource_access", Map.of("another-client",
                        Map.of("roles", List.of("ROL_appIdentipat"))))));
        when(jwtDecoder.decode("no-role-token")).thenReturn(jwt("no-role-token", Map.of()));
        when(jwtDecoder.decode("invalid-token"))
                .thenThrow(new BadJwtException("invalid token"));
        when(recaptcha.isValid("captcha-token", "127.0.0.1")).thenReturn(true);
        when(rhsso.requestToken()).thenReturn(new RhssoTokenService.IssuedToken("issued.jwt.token", 300));
    }

    @Test
    void businessApisRequireRhssoRoleFromClientOrRealmClaims() throws Exception {
        mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/csrf").header(HttpHeaders.AUTHORIZATION, "Bearer wrong-client-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/csrf").header(HttpHeaders.AUTHORIZATION, "Bearer no-role-token"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/csrf").header(HttpHeaders.AUTHORIZATION, "Bearer client-role-token"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/csrf").header(HttpHeaders.AUTHORIZATION, "Bearer realm-role-token"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/csrf").header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsRhssoTokenFromHttpOnlyCookieAndPublishesOnlyTheSiteKey() throws Exception {
        mvc.perform(get("/api/auth/csrf").cookie(new jakarta.servlet.http.Cookie(
                        "AUTH_TOKEN", "client-role-token")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/public/auth/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recaptchaSiteKey").value("test-site-key"));
    }

    @Test
    void captchaMustPassBeforeRhssoTokenIsRequestedAndReturnedInSecureCookie() throws Exception {
        mvc.perform(post("/api/public/auth/session").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"captchaToken\":\"captcha-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.expires_in").value(300))
                .andExpect(cookie().httpOnly("AUTH_TOKEN", true))
                .andExpect(cookie().secure("AUTH_TOKEN", true))
                .andExpect(cookie().path("AUTH_TOKEN", "/api"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.containsString("SameSite=Strict")));
        verify(recaptcha).isValid("captcha-token", "127.0.0.1");
        verify(rhsso).requestToken();
    }

    @Test
    void rejectedCaptchaNeverRequestsAnRhssoToken() throws Exception {
        when(recaptcha.isValid("bad-token", "127.0.0.1")).thenReturn(false);
        mvc.perform(post("/api/public/auth/session").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"captchaToken\":\"bad-token\"}"))
                .andExpect(status().isForbidden());
        verify(rhsso, never()).requestToken();
    }

    private Jwt jwt(String token, Map<String, Object> claims) {
        var builder = Jwt.withTokenValue(token).header("alg", "RS256")
                .claim("iss", "https://rhsso.example.test/auth/realms/test")
                .subject("service-account")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        claims.forEach(builder::claim);
        return builder.build();
    }
}
