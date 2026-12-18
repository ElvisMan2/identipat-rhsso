package com.mnk.identipatpoc.auth;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StandardSessionRepository extends JpaRepository<StandardSession, String> {
    void deleteByExpiresAtBefore(Instant instant);
}
