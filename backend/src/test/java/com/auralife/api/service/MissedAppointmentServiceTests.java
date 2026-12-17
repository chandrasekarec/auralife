package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.AttendanceRecordRequest;
import com.auralife.api.entity.Appointment;
import com.auralife.api.exception.ApiException;
import com.auralife.api.repository.AppointmentRepository;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

class MissedAppointmentServiceTests {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AppointmentRepository appointments = mock(AppointmentRepository.class);
    private final AppointmentService appointmentService = mock(AppointmentService.class);
    private final MissedAppointmentService service =
        new MissedAppointmentService(jdbc, appointments, appointmentService);

    @Test
    void futureAppointmentCannotBeMarkedAsNoShow() {
        UUID appointmentId = UUID.randomUUID();
        Appointment appointment = mock(Appointment.class);
        when(appointments.findByIdForUpdate(appointmentId)).thenReturn(Optional.of(appointment));
        when(appointment.getScheduledStartAt())
            .thenReturn(OffsetDateTime.now(ZoneId.of("Asia/Kolkata")).plusHours(1));

        ApiException error = assertThrows(ApiException.class, () -> service.recordAttendance(
            appointmentId,
            new AttendanceRecordRequest(
                AttendanceRecordRequest.AttendanceStatus.CUSTOMER_NO_SHOW,
                "Customer unavailable",
                null
            ),
            UUID.randomUUID()
        ));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertEquals("APPOINTMENT_NOT_YET_DUE", error.getCode());
        verifyNoInteractions(jdbc, appointmentService);
    }

    @Test
    void healerNoShowReportCannotRecordAnotherAttendanceStatus() {
        ApiException error = assertThrows(ApiException.class, () -> service.reportHealerNoShow(
            UUID.randomUUID(),
            new AttendanceRecordRequest(
                AttendanceRecordRequest.AttendanceStatus.ATTENDED,
                "Customer attended",
                null
            ),
            UUID.randomUUID()
        ));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals("INVALID_HEALER_ATTENDANCE_STATUS", error.getCode());
        verifyNoInteractions(jdbc, appointments, appointmentService);
    }
}
