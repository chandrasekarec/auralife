CREATE TABLE auralife.notifications (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES auralife.users(id) ON DELETE CASCADE,
    category varchar(60) NOT NULL,
    title varchar(180) NOT NULL,
    body text,
    read_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE auralife.contact_messages (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_name varchar(160) NOT NULL,
    sender_email varchar(254),
    message text NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'NEW' CHECK (status IN ('NEW', 'IN_REVIEW', 'CLOSED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
