CREATE SCHEMA IF NOT EXISTS auralife;

CREATE TABLE auralife.roles (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(32) NOT NULL UNIQUE,
    display_name varchar(80) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.users (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email varchar(254) NOT NULL,
    email_normalized varchar(254) NOT NULL UNIQUE,
    password_hash varchar(100) NOT NULL,
    status varchar(24) NOT NULL DEFAULT 'PENDING_ACTIVATION'
        CHECK (status IN ('PENDING_ACTIVATION', 'ACTIVE', 'SUSPENDED', 'DISABLED')),
    email_verified_at timestamptz,
    last_login_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.user_roles (
    user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    role_id uuid NOT NULL REFERENCES auralife.roles(id) ON DELETE RESTRICT,
    assigned_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, role_id)
);

INSERT INTO auralife.roles (code, display_name)
VALUES ('ADMIN', 'Administrator'), ('HEALER', 'Healer'), ('CUSTOMER', 'Customer')
ON CONFLICT (code) DO NOTHING;
