package com.mnk.identipatpoc.auth;

import com.mnk.identipatpoc.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class ProfileAccessResolver {
    private final SessionService sessions;

    public ProfileAccessResolver(SessionService sessions) {
        this.sessions = sessions;
    }

    public AccessPrincipal resolve(HttpServletRequest request, Authentication authentication) {
        if (request.getHeader("Authorization") != null) {
            if (authentication == null || !authentication.isAuthenticated()
                    || !(authentication.getPrincipal() instanceof AccessPrincipal principal)) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "El token ADMIN no es valido.");
            }
            return principal;
        }
        return resolveStandard(request);
    }

    public AccessPrincipal resolveStandard(HttpServletRequest request) {
        if (request.getHeader("Authorization") != null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Se requiere una sesion STANDARD.");
        }
        return AccessPrincipal.of(sessions.resolve(sessions.readToken(request)));
    }
}
