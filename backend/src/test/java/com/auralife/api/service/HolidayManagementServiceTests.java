package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class HolidayManagementServiceTests {
    private final UUID actorId = UUID.randomUUID();
    private JdbcTemplate jdbcTemplate;
    private HolidayManagementService holidays;

    @BeforeEach
    void setUp() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:holiday-" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("CREATE SCHEMA auralife");
        jdbcTemplate.execute("CREATE TABLE auralife.users (id uuid PRIMARY KEY, email varchar(255))");
        jdbcTemplate.execute("""
            CREATE TABLE auralife.holiday_records (
                id uuid PRIMARY KEY,
                holiday_name varchar(160),
                holiday_type varchar(32),
                scope varchar(24),
                approval_status varchar(24),
                start_date date,
                end_date date,
                start_time time,
                end_time time,
                recurrence_weekday smallint,
                description text,
                internal_remarks text,
                notification_required boolean,
                created_by uuid,
                created_by_name varchar(255),
                created_at timestamp with time zone,
                updated_by uuid,
                updated_by_name varchar(255),
                updated_at timestamp with time zone,
                decided_by uuid,
                decision_reason text
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE auralife.holiday_record_healers (
                holiday_id uuid NOT NULL,
                healer_id uuid NOT NULL
            )
            """);
        jdbcTemplate.update("INSERT INTO auralife.users (id, email) VALUES (?, ?)", actorId, "admin@example.test");
        holidays = new HolidayManagementService(jdbcTemplate);
    }

    @Test
    void practiceHolidayBlocksAllHealersForTheWholeDayOnly() {
        LocalDate holidayDate = LocalDate.of(2026, 6, 10);
        insertHoliday("PRACTICE_HOLIDAY", "PRACTICE", holidayDate, holidayDate, null, null, null);

        assertTrue(holidays.isUnavailable(UUID.randomUUID(),
            OffsetDateTime.parse("2026-06-10T09:00:00+05:30"),
            OffsetDateTime.parse("2026-06-10T10:00:00+05:30")));
        assertFalse(holidays.isUnavailable(UUID.randomUUID(),
            OffsetDateTime.parse("2026-06-11T09:00:00+05:30"),
            OffsetDateTime.parse("2026-06-11T10:00:00+05:30")));
    }

    @Test
    void partialHealerLeaveBlocksOnlyThatHealerAndOverlappingTimes() {
        UUID holidayId = insertHoliday("HEALER_LEAVE", "SELECTED_HEALERS",
            LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 10),
            LocalTime.of(10, 0), LocalTime.of(11, 0), null);
        UUID affectedHealer = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.holiday_record_healers (holiday_id, healer_id) VALUES (?, ?)
            """, holidayId, affectedHealer);

        assertTrue(holidays.isUnavailable(affectedHealer,
            OffsetDateTime.parse("2026-06-10T10:30:00+05:30"),
            OffsetDateTime.parse("2026-06-10T11:30:00+05:30")));
        assertFalse(holidays.isUnavailable(UUID.randomUUID(),
            OffsetDateTime.parse("2026-06-10T10:30:00+05:30"),
            OffsetDateTime.parse("2026-06-10T11:30:00+05:30")));
        assertFalse(holidays.isUnavailable(affectedHealer,
            OffsetDateTime.parse("2026-06-10T11:00:00+05:30"),
            OffsetDateTime.parse("2026-06-10T12:00:00+05:30")));
    }

    @Test
    void weeklyOffAppliesOnlyOnItsConfiguredWeekday() {
        insertHoliday("WEEKLY_OFF", "PRACTICE", LocalDate.of(2026, 6, 1),
            null, null, null, 1);

        assertTrue(holidays.isUnavailable(UUID.randomUUID(),
            OffsetDateTime.parse("2026-06-08T09:00:00+05:30"),
            OffsetDateTime.parse("2026-06-08T10:00:00+05:30")));
        assertFalse(holidays.isUnavailable(UUID.randomUUID(),
            OffsetDateTime.parse("2026-06-09T09:00:00+05:30"),
            OffsetDateTime.parse("2026-06-09T10:00:00+05:30")));
    }

    private UUID insertHoliday(
        String type,
        String scope,
        LocalDate startDate,
        LocalDate endDate,
        LocalTime startTime,
        LocalTime endTime,
        Integer recurrenceWeekday
    ) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO auralife.holiday_records (
                id, holiday_name, holiday_type, scope, approval_status, start_date, end_date,
                start_time, end_time, recurrence_weekday, notification_required,
                created_by, created_at, updated_by, updated_at
            ) VALUES (?, ?, ?, ?, 'APPROVED', ?, ?, ?, ?, ?, false, ?, now(), ?, now())
            """, id, type, type, scope, startDate, endDate, startTime, endTime,
            recurrenceWeekday, actorId, actorId);
        return id;
    }
}
