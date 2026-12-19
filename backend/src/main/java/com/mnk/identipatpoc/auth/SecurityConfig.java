package com.mnk.identipatpoc.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnk.identipatpoc.user.Role;
import com.mnk.identipatpoc.user.UserRepository;
import com.mnk.identipatpoc.web.ApiErrors;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.util.UrlPathHelper;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    AuthenticationManager authenticationManager(UserRepository users, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider();
        provider.setPasswordEncoder(encoder);
        provider.setUserDetailsService(identifier -> {
            var user = users.findByUsername(identifier).or(() -> users.findByDni(identifier))
                    .filter(found -> found.getRole() == Role.ADMIN)
                    .orElseThrow(() -> new UsernameNotFoundException("Credenciales ADMIN invalidas."));
            return org.springframework.security.core.userdetails.User.withUsername(user.getUsername())
                    .password(user.getPasswordHash()).roles("ADMIN").build();
        });
        return new ProviderManager(provider);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwt,
                                            ObjectMapper mapper,
                                            @Value("${app.allowed-origin}") String allowedOrigins,
                                            @Value("${seguridad.rhsso.client-id}") String clientId,
                                            @Value("${seguridad.rhsso.required-role}") String requiredRole,
                                            @Value("${app.cookie-secure}") boolean secure) throws Exception {
        var csrf = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrf.setCookiePath("/api");
        csrf.setCookieCustomizer(cookie -> cookie.secure(secure).sameSite("Lax"));
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(allowedOrigins.split("\\s*,\\s*")));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Content-Type", "Accept", "X-Requested-With",
                "Authorization", "X-XSRF-TOKEN"));
        cors.setAllowCredentials(true);
        var corsSource = new UrlBasedCorsConfigurationSource();
        corsSource.registerCorsConfiguration("/api/**", cors);

        http.cors(config -> config.configurationSource(corsSource))
                .csrf(config -> config.csrfTokenRepository(csrf)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        .requireCsrfProtectionMatcher(request -> {
                            if (List.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) {
                                return false;
                            }
                            String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
                            return !path.equals("/api/public/auth/session");
                        }))
                .sessionManagement(config -> config.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(config -> config
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/registro", "/perfil", "/index.html",
                                "/*.js", "/*.css", "/favicon.ico", "/assets/**",
                                "/*.png", "/*.svg", "/*.woff", "/*.woff2").permitAll()
                        .requestMatchers("/api/public/auth/config", "/api/public/auth/session").permitAll()
                        .requestMatchers("/api/admin/**", "/api/auth/admin/logout").access((authentication, context) -> {
                            var authorities = authentication.get().getAuthorities();
                            boolean hasRhssoRole = authorities.stream()
                                    .anyMatch(authority -> requiredRole.equals(authority.getAuthority()));
                            boolean isAdmin = authorities.stream()
                                    .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
                            return new AuthorizationDecision(hasRhssoRole && isAdmin);
                        })
                        .requestMatchers("/api/**").hasAuthority(requiredRole)
                        .anyRequest().denyAll())
                .exceptionHandling(config -> config
                        .authenticationEntryPoint((request, response, exception) ->
                                ApiErrors.write(mapper, response, 401, "Debes iniciar sesion."))
                        .accessDeniedHandler((request, response, exception) ->
                                ApiErrors.write(mapper, response, 403, "Permiso insuficiente o CSRF invalido.")))
                .httpBasic(config -> config.disable()).formLogin(config -> config.disable())
                .logout(config -> config.disable())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .bearerTokenResolver(cookieOrHeaderBearerTokenResolver())
                        .authenticationEntryPoint((request, response, exception) ->
                                ApiErrors.write(mapper, response, 401, "La sesion RH-SSO no es valida o ha vencido."))
                        .accessDeniedHandler((request, response, exception) ->
                                ApiErrors.write(mapper, response, 403, "Permiso insuficiente."))
                        .jwt(config -> config.jwtAuthenticationConverter(rhssoRoleConverter(clientId))))
                .addFilterAfter(new AccessFilter(jwt, mapper), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    private BearerTokenResolver cookieOrHeaderBearerTokenResolver() {
        DefaultBearerTokenResolver defaultResolver = new DefaultBearerTokenResolver();
        return request -> {
            Cookie[] cookies = request.getCookies();
            if (cookies != null) {
                for (Cookie cookie : cookies) {
                    if ("AUTH_TOKEN".equals(cookie.getName())) {
                        return cookie.getValue();
                    }
                }
            }
            return defaultResolver.resolve(request);
        };
    }

    private JwtAuthenticationConverter rhssoRoleConverter(String clientId) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            var roles = new java.util.HashSet<String>();
            addRoles(roles, jwt.getClaim("realm_access"), "roles");
            Map<String, Object> resourceAccess = jwt.getClaim("resource_access");
            if (resourceAccess != null) {
                addRoles(roles, resourceAccess.get(clientId), "roles");
            }
            return roles.stream().map(SimpleGrantedAuthority::new).collect(Collectors.toSet());
        });
        return converter;
    }

    private void addRoles(Set<String> authorities, Object claim, String rolesKey) {
        if (!(claim instanceof Map<?, ?> claimMap)) {
            return;
        }
        Object roles = claimMap.get(rolesKey);
        if (roles instanceof Iterable<?> values) {
            for (Object role : values) {
                if (role instanceof String authority && !authority.isBlank()) {
                    authorities.add(authority);
                }
            }
        }
    }
}
