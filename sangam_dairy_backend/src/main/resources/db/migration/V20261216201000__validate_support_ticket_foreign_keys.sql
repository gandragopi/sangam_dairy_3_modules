-- Validate existing support ticket foreign keys.
-- Preserve historical records and nullable legacy associations.
-- PostgreSQL rejects validation if orphan records exist.

SET LOCAL lock_timeout = '10s';

ALTER TABLE public.support_messages
    VALIDATE CONSTRAINT fk_support_message_ticket;

ALTER TABLE public.support_ticket_audits
    VALIDATE CONSTRAINT fk_support_audit_ticket;
