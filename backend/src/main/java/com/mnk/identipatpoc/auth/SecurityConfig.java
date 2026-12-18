package com.mnk.identipatpoc.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnk.identipatpoc.user.Role;
import com.mnk.identipatpoc.user.UserRepository;
import com.mnk.identipatpoc.web.ApiErrors;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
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
                                            @Value("${app.allowed-origin}") String allowedOrigin,
                                            @Value("${app.cookie-secure}") boolean secure) throws Exception {
        var csrf = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrf.setCookiePath("/api");
        csrf.setCookieCustomizer(cookie -> cookie.secure(secure).sameSite("Lax"));
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(allowedOrigin));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Content-Type", "Authorization", "X-XSRF-TOKEN"));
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
                            if (path.equals("/api/auth/register") || path.equals("/api/auth/standard/login")
                                    || path.equals("/api/auth/standard/logout")) {
                                return true;
                            }
                            return path.equals("/api/profile") && request.getHeader("Authorization") == null;
                        }))
                .sessionManagement(config -> config.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(config -> config
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/admin/login",
                                "/api/auth/standard/login").permitAll()
                        .requestMatchers("/api/admin/**", "/api/auth/admin/logout").hasRole("ADMIN")
                        // La capacidad STANDARD se valida en el resolver funcional, no en Spring Authentication.
                        .requestMatchers("/api/auth/standard/logout", "/api/profile").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/registro", "/perfil", "/index.html",
                                "/*.js", "/*.css", "/favicon.ico", "/assets/**",
                                "/*.png", "/*.svg", "/*.woff", "/*.woff2").permitAll()
                        .anyRequest().denyAll())
                .exceptionHandling(config -> config
                        .authenticationEntryPoint((request, response, exception) ->
                                ApiErrors.write(mapper, response, 401, "Debes iniciar sesion."))
                        .accessDeniedHandler((request, response, exception) ->
                                ApiErrors.write(mapper, response, 403, "Permiso insuficiente o CSRF invalido.")))
                .httpBasic(config -> config.disable()).formLogin(config -> config.disable())
                .logout(config -> config.disable())
                .addFilterBefore(new AccessFilter(jwt, mapper), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
