package com.mnk.identipatpoc.auth;

import com.mnk.identipatpoc.user.Role;
import com.mnk.identipatpoc.user.User;
import com.mnk.identipatpoc.user.UserRepository;
import com.mnk.identipatpoc.web.ApiException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    public static final String ADMIN_COOKIE_NAME = "POC_ADMIN_TOKEN";
    private final SecretKey key;
    private final UserRepository users;
    private final Clock clock;
    private final Duration duration;
    private final boolean secureCookie;

    public JwtService(UserRepository users, Clock clock, @Value("${app.jwt-secret}") String secret,
                      @Value("${app.session-duration}") Duration duration,
                      @Value("${app.cookie-secure}") boolean secureCookie) {
        this.users = users;
        this.clock = clock;
        this.duration = duration;
        this.secureCookie = secureCookie;
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public Instant create(User user, HttpServletResponse response) {
        var now = clock.instant();
        var expiresAt = now.plus(duration);
        String token = Jwts.builder().subject(user.getDni())
                .issuedAt(Date.from(now)).expiration(Date.from(expiresAt)).signWith(key).compact();
        response.addHeader(HttpHeaders.SET_COOKIE, adminCookie(token, duration).toString());
        return expiresAt;
    }

    public User resolve(String token) {
        Claims claims = Jwts.parser().verifyWith(key).clock(() -> Date.from(clock.instant()))
                .build().parseSignedClaims(token).getPayload();
        if (claims.getExpiration() == null || !claims.getExpiration().toInstant().isAfter(clock.instant())) {
            throw invalid();
        }
        return users.findByDni(claims.getSubject())
                .filter(found -> found.getRole() == Role.ADMIN)
                .orElseThrow(JwtService::invalid);
    }

    public void clearAdminCookie(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, adminCookie("", Duration.ZERO).toString());
    }

    private ResponseCookie adminCookie(String token, Duration maxAge) {
        return ResponseCookie.from(ADMIN_COOKIE_NAME, token)
                .httpOnly(true).secure(secureCookie).sameSite("Strict")
                .path("/api").maxAge(maxAge).build();
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "El token ADMIN no es valido.");
    }
}
