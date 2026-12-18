package com.mnk.identipatpoc.user;

import com.mnk.identipatpoc.web.ApiException;
import com.mnk.identipatpoc.web.Contracts.*;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserRepository users;
    private final PasswordEncoder passwords;

    public UserService(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @Transactional
    public Profile register(Registration request) {
        if (users.existsByDni(request.dni()) || users.existsByUsername(request.username())) {
            throw new ApiException(HttpStatus.CONFLICT, "El usuario o DNI ya esta registrado.");
        }
        return Profile.of(users.save(new User(request.username(), request.dni(), Role.STANDARD, null,
                request.firstName(), request.paternalLastName(), request.maternalLastName(),
                request.email(), request.mobilePhone())));
    }

    @Transactional(readOnly = true)
    public Profile profile(Long id) { return Profile.of(find(id)); }

    @Transactional
    public Profile update(Long id, ProfileUpdate request) {
        User user = find(id);
        user.updateProfile(request.firstName(), request.paternalLastName(), request.maternalLastName(),
                request.email(), request.mobilePhone());
        return Profile.of(user);
    }

    @Transactional
    public void changePassword(Long id, PasswordUpdate request) {
        User user = find(id);
        if (user.getRole() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Solo ADMIN puede cambiar contrasena.");
        }
        if (request.currentPassword().getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La contrasena actual es incorrecta.");
        }
        int length = request.newPassword().getBytes(StandardCharsets.UTF_8).length;
        if (length < 8 || length > 72 || !request.newPassword().equals(request.confirmation())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La nueva contrasena debe tener de 8 a 72 bytes y coincidir con la confirmacion.");
        }
        user.changePassword(passwords.encode(request.newPassword()));
    }

    @Transactional
    public void logoutAdmin(Long id) { find(id).invalidateCredentials(); }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, "El usuario de la sesion ya no existe."));
    }
}
