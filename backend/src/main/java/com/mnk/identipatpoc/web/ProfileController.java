package com.mnk.identipatpoc.web;

import com.mnk.identipatpoc.auth.AccessPrincipal;
import com.mnk.identipatpoc.auth.ProfileAccessResolver;
import com.mnk.identipatpoc.user.UserService;
import com.mnk.identipatpoc.web.Contracts.*;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ProfileController {
    private final UserService users;
    private final ProfileAccessResolver access;

    public ProfileController(UserService users, ProfileAccessResolver access) {
        this.users = users;
        this.access = access;
    }

    @GetMapping("/profile")
    public Profile profile(HttpServletRequest request, Authentication authentication) {
        return users.profile(access.resolve(request, authentication).userId());
    }

    @PutMapping("/profile")
    public Profile update(HttpServletRequest request, Authentication authentication,
                          @Valid @RequestBody ProfileUpdate body) {
        return users.update(access.resolve(request, authentication).userId(), body);
    }

    @PutMapping("/admin/profile/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@AuthenticationPrincipal AccessPrincipal principal,
                         @Valid @RequestBody PasswordUpdate request) {
        users.changePassword(principal.userId(), request);
    }
}
