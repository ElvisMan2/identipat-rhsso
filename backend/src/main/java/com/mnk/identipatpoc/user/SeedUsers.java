package com.mnk.identipatpoc.user;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SeedUsers implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordEncoder passwords;

    public SeedUsers(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seed("admin", "11111111", Role.ADMIN, passwords.encode("admin123"), "Administrador");
        seed("user123", "22222222", Role.STANDARD, null, "Usuario");
    }

    private void seed(String username, String dni, Role role, String hash, String name) {
        if (users.existsByUsername(username)) {
            return;
        }
        if (users.existsByDni(dni)) {
            throw new IllegalStateException("El DNI inicial esta ocupado; no se sobrescribiran usuarios.");
        }
        users.save(new User(username, dni, role, hash, name, "Demo", "Local", "", ""));
    }
}
