package com.mnk.identipatpoc.web;

import com.mnk.identipatpoc.auth.JwtService;
import com.mnk.identipatpoc.auth.ProfileAccessResolver;
import com.mnk.identipatpoc.auth.SessionService;
import com.mnk.identipatpoc.user.UserRepository;
import com.mnk.identipatpoc.user.UserService;
import com.mnk.identipatpoc.web.Contracts.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserService userService;
    private final UserRepository users;
    private final AuthenticationManager authentication;
    private final JwtService jwt;
    private final SessionService sessions;
    private final ProfileAccessResolver access;

    public AuthController(UserService userService, UserRepository users,
                          AuthenticationManager authentication, JwtService jwt, SessionService sessions,
                          ProfileAccessResolver access) {
        this.userService = userService;
        this.users = users;
        this.authentication = authentication;
        this.jwt = jwt;
        this.sessions = sessions;
        this.access = access;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getToken(), token.getHeaderName());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Profile register(@Valid @RequestBody Registration request) {
        return userService.register(request);
    }

    @PostMapping("/admin/login")
    public SessionResponse adminLogin(@Valid @RequestBody AdminLogin body,
                                      HttpServletRequest request, HttpServletResponse response) {
        if (body.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Credenciales ADMIN invalidas.");
        }
        try {
            var result = authentication.authenticate(
                    new UsernamePasswordAuthenticationToken(body.username(), body.password()));
            var user = users.findByUsername(result.getName()).orElseThrow();
            sessions.close(request, response);
            return new SessionResponse(jwt.create(user, response));
        } catch (AuthenticationException exception) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Credenciales ADMIN invalidas.");
        }
    }

    @PostMapping("/standard/login")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionResponse standardLogin(@Valid @RequestBody StandardLogin body,
                                         HttpServletRequest request, HttpServletResponse response) {
        return new SessionResponse(sessions.login(body.dni(), request, response));
    }

    @PostMapping("/admin/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void adminLogout(HttpServletResponse response) {
        jwt.clearAdminCookie(response);
    }

    @PostMapping("/standard/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void standardLogout(HttpServletRequest request, HttpServletResponse response) {
        access.resolveStandard(request);
        sessions.close(request, response);
    }
}
