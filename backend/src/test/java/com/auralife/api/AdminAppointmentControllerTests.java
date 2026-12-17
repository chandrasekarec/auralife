package com.auralife.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.auralife.api.controller.AdminAppointmentController;
import com.auralife.api.dto.AppointmentStatusUpdateRequest;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.exception.ApiException;
import com.auralife.api.service.AppointmentService;
import com.auralife.api.service.BookingAvailabilityService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

class AdminAppointmentControllerTests {
    @Test
    void noShowMustUseAttendanceReconciliationEndpoint() {
        AppointmentService appointmentService = mock(AppointmentService.class);
        BookingAvailabilityService availabilityService = mock(BookingAvailabilityService.class);
        AdminAppointmentController controller =
            new AdminAppointmentController(appointmentService, availabilityService);
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(UUID.randomUUID().toString());

        ApiException error = assertThrows(ApiException.class, () -> controller.updateStatus(
            UUID.randomUUID(),
            new AppointmentStatusUpdateRequest(AppointmentStatus.NO_SHOW, null, null, null),
            jwt
        ));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals("ATTENDANCE_RECONCILIATION_REQUIRED", error.getCode());
        verifyNoInteractions(appointmentService);
    }
}
