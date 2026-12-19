package com.mnk.identipatpoc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnk.identipatpoc.auth.SessionService;
import com.mnk.identipatpoc.auth.AccessFilter;
import com.mnk.identipatpoc.auth.JwtService;
import com.mnk.identipatpoc.auth.ProfileAccessResolver;
import com.mnk.identipatpoc.auth.StandardSessionRepository;
import com.mnk.identipatpoc.user.SeedUsers;
import com.mnk.identipatpoc.user.UserRepository;
import jakarta.servlet.http.Cookie;
import java.time.*;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flows;DB_CLOSE_DELAY=-1",
        "app.jwt-secret=test-signing-key-with-at-least-32-bytes",
        "app.session-pepper=test-session-pepper-with-at-least-32-bytes",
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
@WithMockUser(authorities = "ROL_appIdentipat")
class UserFlowsTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired StandardSessionRepository sessions;
    @Autowired SeedUsers seeds;
    @Autowired PasswordEncoder passwords;
    @Autowired MutableClock clock;
    @Autowired JwtService jwt;
    @Autowired ProfileAccessResolver access;
    @Autowired JdbcTemplate jdbc;

    @TestConfiguration
    static class TimeConfig {
        @Bean @Primary
        MutableClock testClock() { return new MutableClock(); }
    }

    static class MutableClock extends Clock {
        private final AtomicReference<Instant> now = new AtomicReference<>();
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    }

    @BeforeEach
    void reset() {
        clock.now.set(Instant.parse("2026-12-18T12:00:00Z"));
        sessions.deleteAll();
        users.deleteAll();
        seeds.run(new DefaultApplicationArguments());
    }

    @Test
    void registrationPageIsPublicAndForwardsToFrontend() throws Exception {
        mvc.perform(get("/registro")).andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));
    }

    @Test
    void publicRegistrationCreatesOnlyStandardWithoutPasswordAndRejectsDuplicates() throws Exception {
        mvc.perform(json(post("/api/auth/register").with(csrf()), registration("demo123", "33333333")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("STANDARD"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        assertThat(users.findByDni("33333333").orElseThrow().getPasswordHash()).isNull();
        mvc.perform(json(post("/api/auth/register").with(csrf()), registration("other123", "33333333")))
                .andExpect(status().isConflict());
        mvc.perform(json(post("/api/auth/register").with(csrf()), registration("demo123", "44444444")))
                .andExpect(status().isConflict());
    }

    @Test
    void registrationRemainsCompatibleWithLegacyRequiredCredentialVersionColumn() throws Exception {
        jdbc.execute("ALTER TABLE app_users ADD COLUMN IF NOT EXISTS credential_version BIGINT DEFAULT 0 NOT NULL");
        jdbc.execute("ALTER TABLE app_users ALTER COLUMN credential_version DROP DEFAULT");
        mvc.perform(json(post("/api/auth/register").with(csrf()), registration("legacydemo", "33333333")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("STANDARD"));
    }

    @Test
    void registrationRejectsPrivilegeFieldsAndInvalidPersonalData() throws Exception {
        var body = new java.util.HashMap<>(registration("demo123", "33333333"));
        body.put("role", "ADMIN");
        mvc.perform(json(post("/api/auth/register").with(csrf()), body)).andExpect(status().isBadRequest());
        body.remove("role");
        body.put("password", "secret123");
        mvc.perform(json(post("/api/auth/register").with(csrf()), body)).andExpect(status().isBadRequest());
        body.remove("password");
        body.put("dni", "user123");
        body.put("firstName", " ");
        body.put("email", "not-an-email");
        mvc.perform(json(post("/api/auth/register").with(csrf()), body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").isArray());
        assertThat(users.count()).isEqualTo(2);
    }

    @Test
    void realCsrfBootstrapIsRequiredForCookieMutations() throws Exception {
        var result = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        Cookie xsrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        mvc.perform(json(post("/api/auth/standard/login"), Map.of("dni", "22222222")))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/auth/standard/login").cookie(xsrf).header("X-XSRF-TOKEN", "wrong"),
                Map.of("dni", "22222222"))).andExpect(status().isForbidden());
        var login = mvc.perform(json(post("/api/auth/standard/login").cookie(xsrf)
                        .header(body.get("headerName").asText(), body.get("token").asText()),
                Map.of("dni", "22222222"))).andExpect(status().isCreated()).andReturn();
        Cookie session = login.getResponse().getCookie(SessionService.COOKIE_NAME);
        mvc.perform(json(put("/api/profile").cookie(session), profile("Cambio")))
                .andExpect(status().isForbidden());
        mvc.perform(json(put("/api/profile").cookie(session, xsrf)
                .header("X-XSRF-TOKEN", body.get("token").asText()), profile("Cambio")))
                .andExpect(status().isOk());
        mvc.perform(json(post("/api/auth/register"), registration("demo123", "33333333")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminUsesPasswordAndJwtAndAcceptsUsernameOrDni() throws Exception {
        Cookie token = adminToken("admin", "admin123");
        mvc.perform(get("/api/profile").cookie(token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dni").value("11111111"))
                .andExpect(jsonPath("$.role").value("ADMIN"));
        assertThat(adminToken("11111111", "admin123")).isNotNull();
        mvc.perform(json(post("/api/auth/admin/login").with(csrf()),
                Map.of("username", "admin", "password", "wrong")))
                .andExpect(status().isUnauthorized());
        mvc.perform(json(post("/api/auth/admin/login").with(csrf()),
                Map.of("username", "user123", "password", "admin123")))
                .andExpect(status().isUnauthorized());
        assertThat(passwords.matches("admin123", users.findByUsername("admin").orElseThrow().getPasswordHash())).isTrue();
    }

    @Test
    void standardUsesCookieNotJwtAndCannotUseAdminDni() throws Exception {
        Cookie session = standardCookie("22222222");
        assertThat(session.isHttpOnly()).isTrue();
        assertThat(session.getPath()).isEqualTo("/api");
        mvc.perform(get("/api/profile").cookie(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("user123"));
        for (String dni : new String[]{"11111111", "99999999"}) {
            mvc.perform(json(post("/api/auth/standard/login").with(csrf()), Map.of("dni", dni)))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(json(post("/api/auth/standard/login").with(csrf()), Map.of("dni", "user123")))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/profile/password").cookie(session).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isForbidden());
    }

    @Test
    void standardCapabilityIsResolvedWithoutCreatingSpringAuthentication() throws Exception {
        Cookie cookie = standardCookie("22222222");
        var request = new MockHttpServletRequest("GET", "/api/profile");
        request.setCookies(cookie);
        SecurityContextHolder.clearContext();
        try {
            new AccessFilter(jwt, mapper).doFilter(request, new MockHttpServletResponse(), (req, res) -> {
                assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
                var resolved = access.resolve(request, null);
                assertThat(users.findById(resolved.userId()).orElseThrow().getDni()).isEqualTo("22222222");
                assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
            });
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void profilesAreIsolatedAndImmutableIdentityFieldsAreRejected() throws Exception {
        mvc.perform(json(post("/api/auth/register").with(csrf()), registration("another", "33333333")))
                .andExpect(status().isCreated());
        Cookie first = standardCookie("22222222");
        Cookie second = standardCookie("33333333");
        mvc.perform(json(put("/api/profile").cookie(first).with(csrf()), profile("Primero")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Primero"));
        mvc.perform(get("/api/profile").cookie(second)).andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Demo"));
        for (String field : new String[]{"dni", "username", "role", "password", "userId"}) {
            var body = new java.util.HashMap<String, Object>(profile("Intruso"));
            body.put(field, "33333333");
            mvc.perform(json(put("/api/profile").cookie(first).with(csrf()), body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/profile").cookie(first)).andExpect(jsonPath("$.firstName").value("Primero"));
    }

    @Test
    void invalidAndExpiredCredentialsDoNotExposeProfilesOrFallBackToCookie() throws Exception {
        mvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
        Cookie session = standardCookie("22222222");
        mvc.perform(get("/api/profile").cookie(new Cookie(SessionService.COOKIE_NAME, "invalid")))
                .andExpect(status().isUnauthorized());
        clock.now.updateAndGet(time -> time.plus(Duration.ofHours(1)));
        mvc.perform(get("/api/profile").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void standardLogoutAndRotationRevokePreviousCookies() throws Exception {
        Cookie first = standardCookie("22222222");
        var rotated = mvc.perform(json(post("/api/auth/standard/login").cookie(first).with(csrf()),
                Map.of("dni", "22222222"))).andExpect(status().isCreated()).andReturn();
        Cookie second = rotated.getResponse().getCookie(SessionService.COOKIE_NAME);
        mvc.perform(get("/api/profile").cookie(first)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/standard/logout").cookie(second).with(csrf()))
                .andExpect(status().isNoContent()).andExpect(cookie().maxAge(SessionService.COOKIE_NAME, 0));
        mvc.perform(get("/api/profile").cookie(second)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/standard/logout").cookie(second).with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/standard/logout").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminLoginRevokesBrowserStandardSession() throws Exception {
        Cookie standard = standardCookie("22222222");
        mvc.perform(json(post("/api/auth/admin/login").cookie(standard).with(csrf()),
                Map.of("username", "admin", "password", "admin123")))
                .andExpect(status().isOk()).andExpect(cookie().maxAge(SessionService.COOKIE_NAME, 0));
        mvc.perform(get("/api/profile").cookie(standard)).andExpect(status().isUnauthorized());
        mvc.perform(json(post("/api/auth/register").cookie(standard).with(csrf()),
                        registration("demo123", "33333333")))
                .andExpect(status().isCreated());
        mvc.perform(json(post("/api/auth/standard/login").cookie(standard).with(csrf()),
                Map.of("dni", "22222222"))).andExpect(status().isCreated());
    }

    @Test
    void passwordChangeRequiresCurrentPasswordButExistingJwtRemainValidUntilExpiration() throws Exception {
        Cookie token = adminToken("admin", "admin123");
        Cookie anotherToken = adminToken("admin", "admin123");
        var endpoint = "/api/admin/profile/password";
        mvc.perform(json(put(endpoint).cookie(token).with(csrf()),
                Map.of("currentPassword", "wrong", "newPassword", "newpass123", "confirmation", "newpass123")))
                .andExpect(status().isBadRequest());
        mvc.perform(json(put(endpoint).cookie(token).with(csrf()),
                Map.of("currentPassword", "admin123", "newPassword", "newpass123", "confirmation", "different")))
                .andExpect(status().isBadRequest());
        mvc.perform(json(put(endpoint).cookie(token).with(csrf()),
                Map.of("currentPassword", "admin123", "newPassword", "newpass123", "confirmation", "newpass123")))
                .andExpect(status().isNoContent());
        for (Cookie old : new Cookie[]{token, anotherToken}) {
            mvc.perform(get("/api/profile").cookie(old))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        }
        mvc.perform(json(post("/api/auth/admin/login").with(csrf()),
                Map.of("username", "admin", "password", "admin123")))
                .andExpect(status().isUnauthorized());
        assertThat(adminToken("admin", "newpass123")).isNotNull();
        clock.now.updateAndGet(time -> time.plus(Duration.ofHours(1)));
        for (Cookie old : new Cookie[]{token, anotherToken}) {
            mvc.perform(get("/api/profile").cookie(old))
                    .andExpect(status().isUnauthorized())
                    .andExpect(cookie().maxAge(JwtService.ADMIN_COOKIE_NAME, 0));
        }
    }

    @Test
    void passwordByteLimitsApplyToUnicodeAndBcryptUpperBound() throws Exception {
        Cookie token = adminToken("admin", "admin123");
        for (String password : new String[]{"short", "a".repeat(73), "\u00e9".repeat(37)}) {
            mvc.perform(json(put("/api/admin/profile/password").cookie(token).with(csrf()),
                    Map.of("currentPassword", "admin123", "newPassword", password, "confirmation", password)))
                    .andExpect(status().isBadRequest());
        }
        String unicode = "\u00e9".repeat(4);
        mvc.perform(json(put("/api/admin/profile/password").cookie(token).with(csrf()),
                Map.of("currentPassword", "admin123", "newPassword", unicode, "confirmation", unicode)))
                .andExpect(status().isNoContent());
        assertThat(adminToken("admin", unicode)).isNotNull();
    }

    @Test
    void adminLogoutDoesNotRevokeJwtAndItsSubjectIsDniWithoutCredentialVersion() throws Exception {
        Cookie token = adminToken("admin", "admin123");
        JsonNode claims = mapper.readTree(java.util.Base64.getUrlDecoder().decode(token.getValue().split("\\.")[1]));
        assertThat(claims.get("sub").asText()).isEqualTo("11111111");
        assertThat(claims.has("version")).isFalse();
        mvc.perform(json(put("/api/profile").cookie(token).with(csrf()), profile("Admin Editado")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Admin Editado"));
        mvc.perform(post("/api/auth/admin/logout").cookie(token).with(csrf()))
                .andExpect(status().isNoContent()).andExpect(cookie().maxAge(JwtService.ADMIN_COOKIE_NAME, 0));
        mvc.perform(get("/api/profile").cookie(token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Admin Editado"));
        mvc.perform(post("/api/auth/standard/logout").cookie(token).with(csrf()))
                .andExpect(status().isUnauthorized());
        clock.now.updateAndGet(time -> time.plus(Duration.ofHours(1)));
        mvc.perform(get("/api/profile").cookie(token))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().maxAge(JwtService.ADMIN_COOKIE_NAME, 0));
    }

    @Test
    void seedsDoNotResetUpdatedProfilesOrPasswords() throws Exception {
        Cookie token = adminToken("admin", "admin123");
        mvc.perform(json(put("/api/profile").cookie(token).with(csrf()), profile("Persistido")))
                .andExpect(status().isOk());
        mvc.perform(json(put("/api/admin/profile/password").cookie(token).with(csrf()),
                Map.of("currentPassword", "admin123", "newPassword", "newpass123", "confirmation", "newpass123")))
                .andExpect(status().isNoContent());
        seeds.run(new DefaultApplicationArguments());
        assertThat(users.count()).isEqualTo(2);
        assertThat(users.findByUsername("admin").orElseThrow().getFirstName()).isEqualTo("Persistido");
        assertThat(adminToken("admin", "newpass123")).isNotNull();
    }

    private Cookie adminToken(String username, String password) throws Exception {
        MvcResult result = mvc.perform(json(post("/api/auth/admin/login").with(csrf()),
                Map.of("username", username, "password", password)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expiresAt").exists()).andReturn();
        Cookie token = result.getResponse().getCookie(JwtService.ADMIN_COOKIE_NAME);
        assertThat(token).isNotNull();
        assertThat(token.isHttpOnly()).isTrue();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("accessToken");
        return token;
    }

    private Cookie standardCookie(String dni) throws Exception {
        var result = mvc.perform(json(post("/api/auth/standard/login").with(csrf()), Map.of("dni", dni)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.accessToken").doesNotExist()).andReturn();
        Cookie cookie = result.getResponse().getCookie(SessionService.COOKIE_NAME);
        assertThat(cookie).isNotNull();
        return cookie;
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor csrf() throws Exception {
        var result = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        var body = mapper.readTree(result.getResponse().getContentAsString());
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(cookie).isNotNull();
        return request -> {
            var cookies = new java.util.ArrayList<Cookie>();
            if (request.getCookies() != null) {
                cookies.addAll(java.util.Arrays.asList(request.getCookies()));
            }
            cookies.add(cookie);
            request.setCookies(cookies.toArray(Cookie[]::new));
            request.addHeader(body.get("headerName").asText(), body.get("token").asText());
            return request;
        };
    }

    private Map<String, String> registration(String username, String dni) {
        var body = new java.util.HashMap<>(profile("Demo"));
        body.put("username", username);
        body.put("dni", dni);
        return body;
    }

    private Map<String, String> profile(String firstName) {
        return Map.of("firstName", firstName, "paternalLastName", "Apellido", "maternalLastName", "Segundo",
                "email", "demo@example.com", "mobilePhone", "999888777");
    }
}
