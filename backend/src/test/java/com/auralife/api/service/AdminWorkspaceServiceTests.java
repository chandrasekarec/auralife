package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auralife.api.entity.TherapySessionStatus;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class AdminWorkspaceServiceTests {
    @Test
    void mapsJdbcIntegerAndShortDurations() {
        assertEquals(Short.valueOf((short) 45), AdminWorkspaceService.shortValue(Integer.valueOf(45)));
        assertEquals(Short.valueOf((short) 30), AdminWorkspaceService.shortValue(Short.valueOf((short) 30)));
    }

    @Test
    void preservesNullDuration() {
        assertNull(AdminWorkspaceService.shortValue(null));
    }

    @Test
    void supportsSessionLifecycleTransitions() {
        assertTrue(AdminWorkspaceService.sessionTransitionAllowed(
            TherapySessionStatus.SCHEDULED, TherapySessionStatus.IN_PROGRESS));
        assertTrue(AdminWorkspaceService.sessionTransitionAllowed(
            TherapySessionStatus.SCHEDULED, TherapySessionStatus.RESCHEDULED));
        assertTrue(AdminWorkspaceService.sessionTransitionAllowed(
            TherapySessionStatus.SCHEDULED, TherapySessionStatus.CANCELLED));
        assertTrue(AdminWorkspaceService.sessionTransitionAllowed(
            TherapySessionStatus.SCHEDULED, TherapySessionStatus.MISSED));
        assertTrue(AdminWorkspaceService.sessionTransitionAllowed(
            TherapySessionStatus.RESCHEDULED, TherapySessionStatus.SCHEDULED));
        assertTrue(AdminWorkspaceService.sessionTransitionAllowed(
            TherapySessionStatus.IN_PROGRESS, TherapySessionStatus.COMPLETED));
        assertFalse(AdminWorkspaceService.sessionTransitionAllowed(
            TherapySessionStatus.COMPLETED, TherapySessionStatus.IN_PROGRESS));
    }

    @Test
    void derivesAssignmentStatusFromStartAndEndDates() {
        LocalDate today = LocalDate.now(IndiaTime.ZONE);
        assertEquals("PENDING", AdminWorkspaceService.assignmentStatus(today.plusDays(1), null));
        assertEquals("COMPLETED", AdminWorkspaceService.assignmentStatus(today.minusDays(2),
            today.minusDays(1)));
        assertEquals("ACTIVE", AdminWorkspaceService.assignmentStatus(today, null));
    }

    @Test
    void enforcesAssignmentStatusTransitions() {
        assertTrue(AdminWorkspaceService.assignmentStatusTransitionAllowed(
            "ACTIVE", "REASSIGNMENT_REQUESTED"));
        assertTrue(AdminWorkspaceService.assignmentStatusTransitionAllowed(
            "REASSIGNMENT_REQUESTED", "ACTIVE"));
        assertFalse(AdminWorkspaceService.assignmentStatusTransitionAllowed(
            "COMPLETED", "ACTIVE"));
        assertFalse(AdminWorkspaceService.assignmentStatusTransitionAllowed(
            "ACTIVE", "REASSIGNED"));
    }
}
