-- Customer support and delivery ownership security.
-- Historical records remain unassigned until verified reconciliation.

-- ============================================================
-- SUPPORT TICKET OWNERSHIP
-- ============================================================

ALTER TABLE public.support_tickets
    ADD COLUMN customer_id VARCHAR(255);

ALTER TABLE public.support_tickets
    ADD CONSTRAINT fk_support_ticket_customer
    FOREIGN KEY (customer_id)
    REFERENCES public.customers(id)
    ON DELETE RESTRICT;

ALTER TABLE public.support_tickets
    ADD CONSTRAINT uq_support_ticket_id_customer
    UNIQUE (id, customer_id);

ALTER TABLE public.support_tickets
    ADD CONSTRAINT chk_owned_support_ticket
    CHECK (
        customer_id IS NULL
        OR (
            customer_key IS NOT NULL
            AND customer_key = customer_id
            AND category IS NOT NULL
            AND length(btrim(category)) > 0
            AND subject IS NOT NULL
            AND length(btrim(subject)) > 0
            AND description IS NOT NULL
            AND length(btrim(description)) > 0
            AND status IS NOT NULL
            AND status IN (
                'OPEN',
                'IN_PROGRESS',
                'RESOLVED',
                'CLOSED'
            )
            AND created_at IS NOT NULL
            AND updated_at IS NOT NULL
            AND (
                assigned_admin_id IS NULL
                OR assigned_admin_id > 0
            )
        )
    );

CREATE INDEX idx_support_ticket_customer_id
    ON public.support_tickets(customer_id, id);

-- ============================================================
-- SUPPORT MESSAGE OWNERSHIP
-- ============================================================

ALTER TABLE public.support_messages
    ADD COLUMN customer_id VARCHAR(255);

ALTER TABLE public.support_messages
    ADD CONSTRAINT fk_support_message_customer
    FOREIGN KEY (customer_id)
    REFERENCES public.customers(id)
    ON DELETE RESTRICT;

ALTER TABLE public.support_messages
    ADD CONSTRAINT fk_support_message_ticket
    FOREIGN KEY (ticket_id)
    REFERENCES public.support_tickets(id)
    ON DELETE RESTRICT
    NOT VALID;

ALTER TABLE public.support_messages
    ADD CONSTRAINT fk_support_message_ticket_owner
    FOREIGN KEY (ticket_id, customer_id)
    REFERENCES public.support_tickets(id, customer_id)
    ON DELETE RESTRICT;

ALTER TABLE public.support_messages
    ADD CONSTRAINT chk_owned_support_message
    CHECK (
        customer_id IS NULL
        OR (
            customer_key IS NOT NULL
            AND customer_key = customer_id
            AND ticket_id IS NOT NULL
            AND ticket_id > 0
            AND length(btrim(message)) > 0
            AND (
                (
                    sender = 'CUSTOMER'
                    AND sender_admin_id IS NULL
                )
                OR (
                    sender = 'ADMIN'
                    AND sender_admin_id IS NOT NULL
                    AND sender_admin_id > 0
                )
            )
        )
    );

CREATE INDEX idx_support_message_customer_id
    ON public.support_messages(
        customer_id,
        created_at,
        id
    );

CREATE INDEX idx_support_message_ticket_id
    ON public.support_messages(
        ticket_id,
        created_at,
        id
    );

-- ============================================================
-- SUPPORT AUDIT INTEGRITY
-- ============================================================

ALTER TABLE public.support_ticket_audits
    ADD CONSTRAINT fk_support_audit_ticket
    FOREIGN KEY (ticket_id)
    REFERENCES public.support_tickets(id)
    ON DELETE RESTRICT
    NOT VALID;

CREATE INDEX idx_support_audit_ticket_id
    ON public.support_ticket_audits(
        ticket_id,
        created_at,
        id
    );

-- ============================================================
-- DELIVERY OWNERSHIP
-- ============================================================

ALTER TABLE public.delivery_schedules
    ADD COLUMN customer_id VARCHAR(255);

ALTER TABLE public.delivery_schedules
    ADD CONSTRAINT fk_delivery_schedule_customer
    FOREIGN KEY (customer_id)
    REFERENCES public.customers(id)
    ON DELETE RESTRICT;

ALTER TABLE public.delivery_schedules
    ADD CONSTRAINT chk_owned_delivery_schedule
    CHECK (
        customer_id IS NULL
        OR (
            customer_key = customer_id
            AND quantity > 0
            AND length(btrim(item_name)) > 0
            AND length(btrim(status)) > 0
        )
    );

CREATE INDEX idx_delivery_schedule_customer_id
    ON public.delivery_schedules(
        customer_id,
        delivery_date,
        id
    );