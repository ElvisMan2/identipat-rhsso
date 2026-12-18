package com.mnk.identipatpoc.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnk.identipatpoc.user.User;
import com.mnk.identipatpoc.web.ApiErrors;
import com.mnk.identipatpoc.web.ApiException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

public class AccessFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final SessionService sessions;
    private final ObjectMapper mapper;

    public AccessFilter(JwtService jwt, SessionService sessions, ObjectMapper mapper) {
        this.jwt = jwt;
        this.sessions = sessions;
        this.mapper = mapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        return "OPTIONS".equals(request.getMethod())
                || List.of("/api/auth/csrf", "/api/auth/register", "/api/auth/admin/login",
                           "/api/auth/standard/login").contains(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        String cookie = sessions.readToken(request);
        if (authorization != null || cookie != null) {
            try {
                User user;
                if (authorization != null) {
                    if (!authorization.startsWith("Bearer ")) {
                        throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Bearer requerido.");
                    }
                    user = jwt.resolve(authorization.substring(7));
                } else {
                    user = sessions.resolve(cookie);
                }
                var authentication = new UsernamePasswordAuthenticationToken(
                        AccessPrincipal.of(user), null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (JwtException | IllegalArgumentException | ApiException exception) {
                ApiErrors.write(mapper, response, 401, "La sesion no es valida o ha vencido.");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
