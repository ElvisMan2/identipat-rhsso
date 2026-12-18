package com.mnk.identipatpoc.auth;

import com.mnk.identipatpoc.user.User;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class StandardSession {
    @Id
    @Column(length = 64)
    private String tokenHash;
    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    private User user;
    @Column(nullable = false)
    private Instant expiresAt;

    protected StandardSession() {}

    public StandardSession(String tokenHash, User user, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.user = user;
        this.expiresAt = expiresAt;
    }

    public User getUser() { return user; }
    public Instant getExpiresAt() { return expiresAt; }
}
