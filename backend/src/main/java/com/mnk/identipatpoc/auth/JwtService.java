package com.mnk.identipatpoc.auth;

import com.mnk.identipatpoc.user.Role;
import com.mnk.identipatpoc.user.User;
import com.mnk.identipatpoc.user.UserRepository;
import com.mnk.identipatpoc.web.ApiException;
import com.mnk.identipatpoc.web.Contracts.LoginResponse;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final SecretKey key;
    private final UserRepository users;
    private final Clock clock;
    private final Duration duration;

    public JwtService(UserRepository users, Clock clock, @Value("${app.jwt-secret}") String secret,
                      @Value("${app.session-duration}") Duration duration) {
        this.users = users;
        this.clock = clock;
        this.duration = duration;
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public LoginResponse create(User user) {
        var now = clock.instant();
        var expiresAt = now.plus(duration);
        String token = Jwts.builder().subject(user.getId().toString())
                .claim("version", user.getCredentialVersion())
                .issuedAt(Date.from(now)).expiration(Date.from(expiresAt)).signWith(key).compact();
        return new LoginResponse("Bearer", token, expiresAt);
    }

    public User resolve(String token) {
        Claims claims = Jwts.parser().verifyWith(key).clock(() -> Date.from(clock.instant()))
                .build().parseSignedClaims(token).getPayload();
        if (claims.getExpiration() == null || !claims.getExpiration().toInstant().isAfter(clock.instant())) {
            throw invalid();
        }
        User user = users.findById(Long.parseLong(claims.getSubject()))
                .filter(found -> found.getRole() == Role.ADMIN)
                .orElseThrow(JwtService::invalid);
        Number version = claims.get("version", Number.class);
        if (version == null || version.longValue() != user.getCredentialVersion()) {
            throw invalid();
        }
        return user;
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "El token ADMIN no es valido.");
    }
}
