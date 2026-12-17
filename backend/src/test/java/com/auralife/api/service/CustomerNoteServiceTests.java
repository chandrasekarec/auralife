package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auralife.api.dto.CustomerNoteUpsertRequest;
import com.auralife.api.exception.ApiException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

@ExtendWith(MockitoExtension.class)
class CustomerNoteServiceTests {
    @Mock private JdbcTemplate jdbc;

    private CustomerNoteService service;
    private UUID customerId;
    private UUID actorId;
    private UUID categoryId;

    @BeforeEach
    void setUp() {
        service = new CustomerNoteService(jdbc);
        customerId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        categoryId = UUID.randomUUID();
    }

    @Test
    void customerLevelNoteIsCreatedWithCreationHistory() {
        UUID noteId = UUID.randomUUID();
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("INSERT INTO auralife.case_notes"),
            eq(UUID.class), any(Object[].class))).thenReturn(noteId);
        when(jdbc.<Map<String, Object>>query(
            contains("SELECT cn.id"),
            org.mockito.ArgumentMatchers.<ResultSetExtractor<Map<String, Object>>>any(),
            any(Object[].class)))
            .thenReturn(Map.of("id", noteId, "scope", "CUSTOMER"));

        Map<String, Object> created = service.createAdminNote(customerId, actorId,
            request("CUSTOMER", "INTERNAL", null, null));

        assertEquals(noteId, created.get("id"));
        ArgumentCaptor<Object[]> insertArguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(contains("INSERT INTO auralife.case_notes"),
            eq(UUID.class), insertArguments.capture());
        assertEquals(customerId, insertArguments.getValue()[0]);
        assertEquals(null, insertArguments.getValue()[1]);
        assertEquals("CUSTOMER", insertArguments.getValue()[4]);
        verify(jdbc).update(contains("INSERT INTO auralife.customer_note_history"),
            any(Object[].class));
    }

    @Test
    void editingNoteCreatesAnAdditionalHistoryRevision() {
        UUID noteId = UUID.randomUUID();
        Map<String, Object> locked = new LinkedHashMap<>();
        locked.put("id", noteId);
        locked.put("scope", "CUSTOMER");
        locked.put("caseEpisodeId", null);
        locked.put("therapySessionId", null);
        locked.put("relatedBookingId", null);
        locked.put("archivedAt", null);
        locked.put("entryType", "GENERAL");
        locked.put("approvalStatus", "DRAFT");
        when(jdbc.<Map<String, Object>>query(
            anyString(),
            org.mockito.ArgumentMatchers.<ResultSetExtractor<Map<String, Object>>>any(),
            any(Object[].class)))
            .thenAnswer(invocation -> {
                String sql = invocation.getArgument(0, String.class);
                if (sql.contains("FOR UPDATE")) return locked;
                return Map.of("id", noteId, "revision", 2);
            });
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        Map<String, Object> updated = service.updateNote(customerId, noteId, actorId,
            request("CUSTOMER", "INTERNAL", null, null));

        assertEquals(noteId, updated.get("id"));
        verify(jdbc).update(contains("note_revision = note_revision + 1"), any(Object[].class));
        verify(jdbc).update(contains("INSERT INTO auralife.customer_note_history"),
            any(Object[].class));
    }

    @Test
    void healerCannotCreateSharedNotes() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);

        ApiException error = assertThrows(ApiException.class, () ->
            service.createHealerNote(customerId, actorId,
                request("CASE", "SHARED", UUID.randomUUID(), null)));

        assertEquals("NOTE_VISIBILITY_ADMIN_ONLY", error.getCode());
    }

    @Test
    void healerCannotCreateNotesForAnUnassignedCase() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class)))
            .thenReturn(1, 1, 0);

        ApiException error = assertThrows(ApiException.class, () ->
            service.createHealerNote(customerId, actorId,
                request("CASE", "INTERNAL", UUID.randomUUID(), null)));

        assertEquals("CASE_NOT_ASSIGNED", error.getCode());
    }

    private CustomerNoteUpsertRequest request(
        String scope, String visibility, UUID caseId, UUID sessionId
    ) {
        return new CustomerNoteUpsertRequest(
            "Customer preference", scope, categoryId, "Prefers morning appointments.",
            caseId, sessionId, null, visibility, "NORMAL"
        );
    }
}
