package com.mnk.identipatpoc.auth;

import com.mnk.identipatpoc.user.Role;
import com.mnk.identipatpoc.user.User;

public record AccessPrincipal(Long userId, Role role) {
    public static AccessPrincipal of(User user) {
        return new AccessPrincipal(user.getId(), user.getRole());
    }
}
