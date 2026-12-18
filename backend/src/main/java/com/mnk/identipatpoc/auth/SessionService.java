package com.mnk.identipatpoc.auth;

import com.mnk.identipatpoc.user.Role;
import com.mnk.identipatpoc.user.User;
import com.mnk.identipatpoc.user.UserRepository;
import com.mnk.identipatpoc.web.ApiException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {
    public static final String COOKIE_NAME = "POC_STANDARD_SESSION";
    private final StandardSessionRepository sessions;
    private final UserRepository users;
    private final Clock clock;
    private final Duration duration;
    private final byte[] pepper;
    private final boolean secure;
    private final SecureRandom random = new SecureRandom();

    public SessionService(StandardSessionRepository sessions, UserRepository users, Clock clock,
                          @Value("${app.session-duration}") Duration duration,
                          @Value("${app.session-pepper}") String pepper,
                          @Value("${app.cookie-secure}") boolean secure) {
        this.sessions = sessions;
        this.users = users;
        this.clock = clock;
        this.duration = duration;
        this.pepper = pepper.getBytes(StandardCharsets.UTF_8);
        if (this.pepper.length < 32) {
            throw new IllegalArgumentException("SESSION_PEPPER debe tener al menos 32 bytes.");
        }
        this.secure = secure;
    }

    @Transactional
    public Instant login(String dni, HttpServletRequest request, HttpServletResponse response) {
        User user = users.findByDni(dni).filter(found -> found.getRole() == Role.STANDARD)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "DNI STANDARD no registrado."));
        revoke(readToken(request));
        sessions.deleteByExpiresAtBefore(clock.instant());
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = clock.instant().plus(duration);
        sessions.save(new StandardSession(hash(token), user, expiresAt));
        cookie(response, token, duration);
        return expiresAt;
    }

    @Transactional(readOnly = true)
    public User resolve(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            throw required();
        }
        return sessions.findById(hash(token))
                .filter(session -> session.getExpiresAt().isAfter(clock.instant()))
                .map(StandardSession::getUser)
                .filter(user -> user.getRole() == Role.STANDARD)
                .orElseThrow(SessionService::required);
    }

    @Transactional
    public void close(HttpServletRequest request, HttpServletResponse response) {
        revoke(readToken(request));
        cookie(response, "", Duration.ZERO);
    }

    public String readToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        return cookies == null ? null : Arrays.stream(cookies)
                .filter(cookie -> COOKIE_NAME.equals(cookie.getName()))
                .map(Cookie::getValue).findFirst().orElse(null);
    }

    private void revoke(String token) {
        if (token != null && token.matches("[A-Za-z0-9_-]{43}")) {
            sessions.deleteById(hash(token));
        }
    }

    private void cookie(HttpServletResponse response, String token, Duration maxAge) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE_NAME, token)
                .httpOnly(true).secure(secure).sameSite("Lax").path("/api")
                .maxAge(maxAge).build().toString());
    }

    private String hash(String token) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("No se pudo proteger el token de sesion.", exception);
        }
    }

    private static ApiException required() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "La sesion STANDARD no es valida o ha vencido.");
    }
}
