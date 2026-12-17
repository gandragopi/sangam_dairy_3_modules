-- Convert support event timestamps to timezone-aware timestamps.
-- Historical records require an approved timezone conversion strategy.

LOCK TABLE
    public.support_tickets,
    public.support_messages,
    public.support_ticket_audits
IN ACCESS EXCLUSIVE MODE;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.support_tickets)
       OR EXISTS (SELECT 1 FROM public.support_messages)
       OR EXISTS (SELECT 1 FROM public.support_ticket_audits)
    THEN
        RAISE EXCEPTION
            'Historical support timestamps require approved timezone reconciliation.';
    END IF;
END
$$;

ALTER TABLE public.support_tickets
    ALTER COLUMN created_at
        TYPE TIMESTAMP(6) WITH TIME ZONE
        USING created_at AT TIME ZONE 'Asia/Kolkata',
    ALTER COLUMN updated_at
        TYPE TIMESTAMP(6) WITH TIME ZONE
        USING updated_at AT TIME ZONE 'Asia/Kolkata',
    ALTER COLUMN resolved_at
        TYPE TIMESTAMP(6) WITH TIME ZONE
        USING resolved_at AT TIME ZONE 'Asia/Kolkata',
    ALTER COLUMN closed_at
        TYPE TIMESTAMP(6) WITH TIME ZONE
        USING closed_at AT TIME ZONE 'Asia/Kolkata';

ALTER TABLE public.support_messages
    ALTER COLUMN created_at
        TYPE TIMESTAMP(6) WITH TIME ZONE
        USING created_at AT TIME ZONE 'Asia/Kolkata';

ALTER TABLE public.support_ticket_audits
    ALTER COLUMN created_at
        TYPE TIMESTAMP(6) WITH TIME ZONE
        USING created_at AT TIME ZONE 'Asia/Kolkata';
