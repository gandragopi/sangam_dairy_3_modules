-- Enforce database-level ownership for customer addresses.
-- Preserve existing records and reject invalid ownership.
-- Customer deletion must not silently delete addresses.

SET LOCAL lock_timeout = '10s';

LOCK TABLE public.customers
    IN SHARE ROW EXCLUSIVE MODE;

LOCK TABLE public.addresses
    IN ACCESS EXCLUSIVE MODE;

DO $$
BEGIN

    IF EXISTS (
        SELECT 1
        FROM public.addresses
        WHERE customer_key IS NULL
           OR btrim(
               customer_key,
               ' ' || chr(9) || chr(10) ||
               chr(13) || chr(12) || chr(11)
           ) = ''
    ) THEN

        RAISE EXCEPTION
            'Address ownership migration rejected: invalid customer keys exist.';

    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.addresses a
        LEFT JOIN public.customers c
            ON c.id = a.customer_key
        WHERE c.id IS NULL
    ) THEN

        RAISE EXCEPTION
            'Address ownership migration rejected: orphan addresses exist.';

    END IF;

END
$$;

ALTER TABLE public.addresses
    ADD CONSTRAINT ck_addresses_customer_key_not_blank
    CHECK (
        btrim(
            customer_key,
            ' ' || chr(9) || chr(10) ||
            chr(13) || chr(12) || chr(11)
        ) <> ''
    );

ALTER TABLE public.addresses
    ADD CONSTRAINT fk_addresses_customer
    FOREIGN KEY (customer_key)
    REFERENCES public.customers(id)
    ON UPDATE RESTRICT
    ON DELETE RESTRICT;

CREATE INDEX idx_addresses_customer_key
    ON public.addresses(customer_key);