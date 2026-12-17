-- Explicit payment-to-order association.
-- Historical payments remain unassigned.

ALTER TABLE public.payments
    ADD COLUMN order_id BIGINT;

ALTER TABLE public.payments
    ADD CONSTRAINT fk_payments_order
    FOREIGN KEY (order_id)
    REFERENCES public.orders(id)
    ON DELETE RESTRICT;


-- One payment record per newly linked order.

CREATE UNIQUE INDEX uq_linked_payment_order
    ON public.payments(order_id)
    WHERE order_id IS NOT NULL;


-- Prevent duplicate references among linked payments.

CREATE UNIQUE INDEX uq_linked_payment_reference
    ON public.payments(payment_reference)
    WHERE order_id IS NOT NULL;


-- Validate newly linked payment records.

ALTER TABLE public.payments
    ADD CONSTRAINT chk_linked_payment_amount
    CHECK (
        order_id IS NULL
        OR (
            amount IS NOT NULL
            AND amount > 0
            AND amount <> 'NaN'::numeric
        )
    );

ALTER TABLE public.payments
    ADD CONSTRAINT chk_linked_payment_reference
    CHECK (
        order_id IS NULL
        OR (
            payment_reference IS NOT NULL
            AND LENGTH(TRIM(payment_reference)) > 0
        )
    );

ALTER TABLE public.payments
    ADD CONSTRAINT chk_linked_payment_status
    CHECK (
        order_id IS NULL
        OR (
            status IS NOT NULL
            AND status IN ('PENDING', 'SUCCESS', 'FAILED')
        )
    );


-- Reserve the UUID-based order key namespace.
-- Prevent collisions between owned and historical orders
-- using the same generated key format.

CREATE UNIQUE INDEX uq_generated_order_key
    ON public.orders(order_key)
    WHERE order_key ~
        '^ORD-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$';