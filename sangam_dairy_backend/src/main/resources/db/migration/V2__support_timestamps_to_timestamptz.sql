-- Convert existing Support timestamps from IST local time to absolute instants.
-- Preserve microsecond precision and existing NULL values.

ALTER TABLE public.support_tickets
    ALTER COLUMN created_at TYPE TIMESTAMP(6) WITH TIME ZONE
        USING created_at AT TIME ZONE 'Asia/Kolkata',
    ALTER COLUMN updated_at TYPE TIMESTAMP(6) WITH TIME ZONE
        USING updated_at AT TIME ZONE 'Asia/Kolkata',
    ALTER COLUMN resolved_at TYPE TIMESTAMP(6) WITH TIME ZONE
        USING resolved_at AT TIME ZONE 'Asia/Kolkata',
    ALTER COLUMN closed_at TYPE TIMESTAMP(6) WITH TIME ZONE
        USING closed_at AT TIME ZONE 'Asia/Kolkata';

ALTER TABLE public.support_messages
    ALTER COLUMN created_at TYPE TIMESTAMP(6) WITH TIME ZONE
        USING created_at AT TIME ZONE 'Asia/Kolkata';

ALTER TABLE public.support_ticket_audits
    ALTER COLUMN created_at TYPE TIMESTAMP(6) WITH TIME ZONE
        USING created_at AT TIME ZONE 'Asia/Kolkata';
