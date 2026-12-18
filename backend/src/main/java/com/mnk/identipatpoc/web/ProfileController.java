package com.mnk.identipatpoc.web;

import com.mnk.identipatpoc.auth.AccessPrincipal;
import com.mnk.identipatpoc.user.UserService;
import com.mnk.identipatpoc.web.Contracts.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ProfileController {
    private final UserService users;

    public ProfileController(UserService users) { this.users = users; }

    @GetMapping("/profile")
    public Profile profile(@AuthenticationPrincipal AccessPrincipal principal) {
        return users.profile(principal.userId());
    }

    @PutMapping("/profile")
    public Profile update(@AuthenticationPrincipal AccessPrincipal principal,
                          @Valid @RequestBody ProfileUpdate request) {
        return users.update(principal.userId(), request);
    }

    @PutMapping("/admin/profile/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@AuthenticationPrincipal AccessPrincipal principal,
                         @Valid @RequestBody PasswordUpdate request) {
        users.changePassword(principal.userId(), request);
    }
}
