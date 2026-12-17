package com.auralife.api;

import org.springframework.jdbc.core.JdbcTemplate;

final class PricingTestSchema {
    private PricingTestSchema() {
    }

    static void create(JdbcTemplate jdbcTemplate) {
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.appointment_slot_reservations (
                id uuid DEFAULT random_uuid() PRIMARY KEY,
                healer_id uuid NOT NULL REFERENCES auralife.healers(id),
                requested_start_at timestamp with time zone NOT NULL,
                requested_end_at timestamp with time zone NOT NULL,
                reservation_token uuid NOT NULL UNIQUE,
                expires_at timestamp with time zone NOT NULL,
                consumed_at timestamp with time zone,
                appointment_id uuid REFERENCES auralife.appointments(id),
                created_at timestamp with time zone NOT NULL DEFAULT now()
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.holiday_records (
                id uuid DEFAULT random_uuid() PRIMARY KEY,
                holiday_name varchar(160) NOT NULL,
                holiday_type varchar(32) NOT NULL,
                scope varchar(24) NOT NULL,
                approval_status varchar(24) NOT NULL,
                start_date date NOT NULL,
                end_date date,
                start_time time,
                end_time time,
                recurrence_weekday smallint,
                description text,
                internal_remarks text,
                notification_required boolean NOT NULL DEFAULT false,
                created_by uuid NOT NULL REFERENCES auralife.users(id),
                created_at timestamp with time zone NOT NULL DEFAULT now(),
                updated_by uuid NOT NULL REFERENCES auralife.users(id),
                updated_at timestamp with time zone NOT NULL DEFAULT now(),
                decided_by uuid REFERENCES auralife.users(id),
                decided_at timestamp with time zone,
                decision_reason text
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.communication_automation_rules (
                id uuid DEFAULT random_uuid() PRIMARY KEY,
                code varchar(80) NOT NULL,
                name varchar(160) NOT NULL,
                event_type varchar(80) NOT NULL,
                channel varchar(16) NOT NULL,
                template_code varchar(80) NOT NULL,
                enabled boolean NOT NULL DEFAULT true,
                schedule_offset_minutes integer,
                quiet_hours_start time,
                quiet_hours_end time,
                consent_required boolean NOT NULL DEFAULT true,
                config jsonb NOT NULL DEFAULT '{}'::jsonb,
                created_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
                updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
                created_at timestamp with time zone NOT NULL DEFAULT now(),
                updated_at timestamp with time zone NOT NULL DEFAULT now(),
                CONSTRAINT uq_communication_automation_rule UNIQUE (code, channel)
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.communication_preferences (
                customer_id uuid NOT NULL REFERENCES auralife.customers(id) ON DELETE CASCADE,
                channel varchar(16) NOT NULL,
                enabled boolean NOT NULL DEFAULT true,
                preferred_language varchar(8) NOT NULL DEFAULT 'EN',
                quiet_hours_start time,
                quiet_hours_end time,
                opted_out_at timestamp with time zone,
                updated_by uuid REFERENCES auralife.users(id) ON DELETE SET NULL,
                updated_at timestamp with time zone NOT NULL DEFAULT now(),
                PRIMARY KEY (customer_id, channel)
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.customer_consent_records (
                id uuid DEFAULT random_uuid() PRIMARY KEY,
                customer_id uuid NOT NULL REFERENCES auralife.customers(id),
                consent_purpose varchar(24) NOT NULL,
                channel varchar(24) NOT NULL,
                accepted boolean NOT NULL,
                consent_version varchar(40) NOT NULL,
                consented_at timestamp with time zone NOT NULL DEFAULT now(),
                revoked_at timestamp with time zone,
                recorded_by uuid REFERENCES auralife.users(id)
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.pricing_configurations (
                id uuid DEFAULT random_uuid() PRIMARY KEY,
                configuration_type varchar(24) NOT NULL,
                code varchar(80) NOT NULL UNIQUE,
                name varchar(160) NOT NULL,
                description varchar(1000),
                session_type varchar(20),
                session_duration_minutes integer,
                standard_price numeric(12,2) NOT NULL DEFAULT 0,
                discounted_price numeric(12,2),
                tax_applicable boolean NOT NULL DEFAULT false,
                active boolean NOT NULL DEFAULT true,
                effective_from date NOT NULL,
                session_count integer,
                validity_days integer,
                discount_type varchar(24),
                discount_value numeric(12,2),
                max_discount_amount numeric(12,2),
                coupon_code varchar(80),
                offer_start_at timestamp with time zone,
                offer_end_at timestamp with time zone,
                created_by uuid,
                updated_by uuid,
                created_at timestamp with time zone NOT NULL DEFAULT now(),
                updated_at timestamp with time zone NOT NULL DEFAULT now(),
                version bigint NOT NULL DEFAULT 0
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS auralife.pricing_snapshots (
                id uuid DEFAULT random_uuid() PRIMARY KEY,
                source_type varchar(24) NOT NULL,
                source_id uuid NOT NULL,
                configuration_id uuid,
                snapshot jsonb NOT NULL,
                confirmed_at timestamp with time zone NOT NULL DEFAULT now(),
                UNIQUE(source_type, source_id)
            )
            """);
        jdbcTemplate.execute("ALTER TABLE auralife.appointments ADD COLUMN IF NOT EXISTS pricing_snapshot_id uuid");
        jdbcTemplate.execute("ALTER TABLE auralife.healing_plans ADD COLUMN IF NOT EXISTS pricing_snapshot_id uuid");
        jdbcTemplate.execute("""
            MERGE INTO auralife.pricing_configurations(
                id, configuration_type, code, name, description, session_type,
                session_duration_minutes, standard_price, active, effective_from,
                session_count, validity_days
            ) KEY(code)
            VALUES
            (random_uuid(), 'SERVICE', 'DISTANCE_HEALING', 'Distance Healing', '', 'DISTANCE', 60, 300, true, current_date, NULL, NULL),
            (random_uuid(), 'SERVICE', 'IN_PERSON_HEALING', 'In-Person Healing', '', 'IN_PERSON', 60, 300, true, current_date, NULL, NULL),
            (random_uuid(), 'SERVICE', 'ONLINE_HEALING', 'Online Healing', '', 'ONLINE', 60, 300, true, current_date, NULL, NULL),
            (random_uuid(), 'SERVICE', 'FREE_TRIAL_SESSION', 'Free Trial Session', '', NULL, 60, 0, true, current_date, NULL, NULL),
            (random_uuid(), 'HEALING_PACKAGE', 'HEALING_PACKAGE_18', '18 Sessions', '', NULL, 60, 5400, true, current_date, 18, 365),
            (random_uuid(), 'MAINTENANCE_PACKAGE', 'MAINTENANCE_PACKAGE_4', '4 Sessions', '', NULL, 60, 1000, true, current_date, 4, 120),
            (random_uuid(), 'MAINTENANCE_PACKAGE', 'MAINTENANCE_PACKAGE_3', '3 Sessions', '', NULL, 60, 750, true, current_date, 3, 90),
            (random_uuid(), 'MAINTENANCE_PACKAGE', 'MAINTENANCE_PACKAGE_2', '2 Sessions', '', NULL, 60, 500, true, current_date, 2, 60)
            """);
    }
}
