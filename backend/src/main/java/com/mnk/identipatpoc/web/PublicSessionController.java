package com.mnk.identipatpoc.web;

import com.mnk.identipatpoc.auth.RecaptchaService;
import com.mnk.identipatpoc.auth.RhssoTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/auth")
public class PublicSessionController {
    private final RecaptchaService recaptcha;
    private final RhssoTokenService rhsso;
    private final String siteKey;
    private final boolean secureCookie;

    public PublicSessionController(RecaptchaService recaptcha, RhssoTokenService rhsso,
                                   @Value("${seguridad.recaptcha.site-key}") String siteKey,
                                   @Value("${app.cookie-secure}") boolean secureCookie) {
        this.recaptcha = recaptcha;
        this.rhsso = rhsso;
        this.siteKey = siteKey;
        this.secureCookie = secureCookie;
    }

    @GetMapping("/config")
    public Map<String, String> publicConfig() {
        return Map.of("recaptchaSiteKey", siteKey);
    }

    @PostMapping("/session")
    public ResponseEntity<Map<String, Object>> createSession(
            @Valid @RequestBody SessionRequest request, HttpServletRequest servletRequest) {
        if (!recaptcha.isValid(request.captchaToken(), servletRequest.getRemoteAddr())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("mensaje", "Validacion de reCAPTCHA fallida o expirada."));
        }

        RhssoTokenService.IssuedToken token = rhsso.requestToken();
        ResponseCookie cookie = ResponseCookie.from("AUTH_TOKEN", token.accessToken())
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/api")
                .maxAge(token.expiresIn())
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("authenticated", true, "expires_in", token.expiresIn()));
    }

    public record SessionRequest(@NotBlank String captchaToken) {}
}
