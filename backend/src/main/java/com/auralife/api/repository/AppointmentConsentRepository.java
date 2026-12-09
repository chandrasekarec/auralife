package com.auralife.api.repository;

import com.auralife.api.entity.AppointmentConsent;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentConsentRepository extends JpaRepository<AppointmentConsent, UUID> {
    boolean existsByAppointmentIdAndConsentType(UUID appointmentId, String consentType);
}
