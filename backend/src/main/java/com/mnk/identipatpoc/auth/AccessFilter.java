package com.mnk.identipatpoc.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnk.identipatpoc.user.User;
import com.mnk.identipatpoc.web.ApiErrors;
import com.mnk.identipatpoc.web.ApiException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

public class AccessFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final ObjectMapper mapper;

    public AccessFilter(JwtService jwt, ObjectMapper mapper) {
        this.jwt = jwt;
        this.mapper = mapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        return "OPTIONS".equals(request.getMethod())
                || List.of("/api/public/auth/config", "/api/public/auth/session").contains(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String adminToken = readAdminToken(request);
        if (adminToken == null) {
            chain.doFilter(request, response);
            return;
        }

        try {
            User user = jwt.resolve(adminToken);
            var authorities = new ArrayList<GrantedAuthority>();
            var existing = SecurityContextHolder.getContext().getAuthentication();
            if (existing != null) {
                authorities.addAll(existing.getAuthorities());
            }
            authorities.addAll(List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                    "ROLE_" + user.getRole().name())));
            var authentication = new UsernamePasswordAuthenticationToken(
                    AccessPrincipal.of(user), null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (JwtException | IllegalArgumentException | ApiException exception) {
            jwt.clearAdminCookie(response);
            ApiErrors.write(mapper, response, 401, "La sesion ADMIN no es valida o ha vencido.");
            return;
        }
        chain.doFilter(request, response);
    }

    private String readAdminToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        return cookies == null ? null : Arrays.stream(cookies)
                .filter(cookie -> JwtService.ADMIN_COOKIE_NAME.equals(cookie.getName()))
                .map(Cookie::getValue).findFirst().orElse(null);
    }
}
