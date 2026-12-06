package com.auralife.api.repository;

import com.auralife.api.entity.TherapySession;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TherapySessionRepository extends JpaRepository<TherapySession, UUID> {
    Optional<TherapySession> findByAppointmentId(UUID appointmentId);
}
