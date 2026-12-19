package com.mnk.identipatpoc.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class ProfileAccessResolver {
    private final SessionService sessions;

    public ProfileAccessResolver(SessionService sessions) {
        this.sessions = sessions;
    }

    public AccessPrincipal resolve(HttpServletRequest request, Authentication authentication) {
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AccessPrincipal principal) {
            return principal;
        }
        return resolveStandard(request);
    }

    public AccessPrincipal resolveStandard(HttpServletRequest request) {
        return AccessPrincipal.of(sessions.resolve(sessions.readToken(request)));
    }
}
