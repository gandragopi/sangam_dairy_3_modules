-- Customer account authentication security.
-- Preserve existing customer records and contact information.
-- Existing contact details are not automatically trusted.

ALTER TABLE public.customers
    ADD COLUMN email_verified boolean NOT NULL DEFAULT false,
    ADD COLUMN email_verified_at timestamp(6) with time zone,
    ADD COLUMN mobile_verified boolean NOT NULL DEFAULT false,
    ADD COLUMN mobile_verified_at timestamp(6) with time zone,
    ADD COLUMN password_changed_at timestamp(6) with time zone,
    ADD COLUMN token_version bigint NOT NULL DEFAULT 0;

ALTER TABLE public.customers
    ADD CONSTRAINT ck_customer_email_verification
        CHECK (
            (
                email_verified = false
                AND email_verified_at IS NULL
            )
            OR
            (
                email_verified = true
                AND email_verified_at IS NOT NULL
                AND email IS NOT NULL
                AND btrim(email) <> ''
            )
        ),

    ADD CONSTRAINT ck_customer_mobile_verification
        CHECK (
            (
                mobile_verified = false
                AND mobile_verified_at IS NULL
            )
            OR
            (
                mobile_verified = true
                AND mobile_verified_at IS NOT NULL
                AND phone IS NOT NULL
                AND phone ~ '^[6-9][0-9]{9}$'
            )
        ),

    ADD CONSTRAINT ck_customer_token_version
        CHECK (token_version >= 0);

-- Prevent multiple verified accounts from sharing
-- the same normalized email identity.

CREATE UNIQUE INDEX uq_customers_verified_email
    ON public.customers (lower(btrim(email)))
    WHERE email_verified = true;
