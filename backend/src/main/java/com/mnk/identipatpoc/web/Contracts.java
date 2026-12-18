package com.mnk.identipatpoc.web;

import com.mnk.identipatpoc.user.Role;
import com.mnk.identipatpoc.user.User;
import jakarta.validation.constraints.*;
import java.time.Instant;

public final class Contracts {
    private Contracts() {}

    public record Registration(
            @NotBlank @Pattern(regexp = "[a-zA-Z][a-zA-Z0-9_.-]{2,39}") String username,
            @NotBlank @Pattern(regexp = "\\d{8}") String dni,
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String paternalLastName,
            @NotBlank @Size(max = 80) String maternalLastName,
            @Email @Size(max = 120) String email,
            @Pattern(regexp = "[0-9+() -]{0,20}") String mobilePhone) {}

    public record ProfileUpdate(
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String paternalLastName,
            @NotBlank @Size(max = 80) String maternalLastName,
            @Email @Size(max = 120) String email,
            @Pattern(regexp = "[0-9+() -]{0,20}") String mobilePhone) {}

    public record AdminLogin(@NotBlank @Size(max = 40) String username,
                             @NotBlank @Size(max = 72) String password) {}
    public record StandardLogin(@NotBlank @Pattern(regexp = "\\d{8}") String dni) {}
    public record PasswordUpdate(@NotBlank @Size(max = 72) String currentPassword,
                                 @NotBlank @Size(max = 72) String newPassword,
                                 @NotBlank @Size(max = 72) String confirmation) {}
    public record LoginResponse(String tokenType, String accessToken, Instant expiresAt) {}
    public record SessionResponse(Instant expiresAt) {}
    public record CsrfResponse(String token, String headerName) {}
    public record Profile(String username, String dni, Role role, String firstName,
                          String paternalLastName, String maternalLastName,
                          String email, String mobilePhone) {
        public static Profile of(User user) {
            return new Profile(user.getUsername(), user.getDni(), user.getRole(),
                    user.getFirstName(), user.getPaternalLastName(), user.getMaternalLastName(),
                    user.getEmail(), user.getMobilePhone());
        }
    }
}
