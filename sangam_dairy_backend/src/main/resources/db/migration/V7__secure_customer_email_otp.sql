-- Secure customer email OTP and registration verification.
-- Preserve existing customer and OTP records.

ALTER TABLE public.email_otps
    ADD COLUMN challenge_id uuid,
    ADD COLUMN invalidated_at timestamp(6) with time zone,
    ADD COLUMN verified_at timestamp(6) with time zone,
    ADD COLUMN verification_token_hash varchar(64),
    ADD COLUMN verification_token_expires_at timestamp(6) with time zone,
    ADD COLUMN verification_token_consumed_at timestamp(6) with time zone;

-- Legacy OTPs were not protected by the new HMAC mechanism.
-- Invalidate them and remove their obsolete hashes.

UPDATE public.email_otps
SET challenge_id = gen_random_uuid(),
    invalidated_at = CURRENT_TIMESTAMP,
    otp_hash = repeat('0', 64),
    verified = false;

ALTER TABLE public.email_otps
    ALTER COLUMN challenge_id SET NOT NULL;

ALTER TABLE public.email_otps
    ADD CONSTRAINT uq_email_otps_challenge_id
        UNIQUE (challenge_id);

ALTER TABLE public.email_otps
    ADD CONSTRAINT ck_email_otps_token_hash
        CHECK (
            verification_token_hash IS NULL
            OR verification_token_hash ~ '^[0-9a-f]{64}$'
        );

ALTER TABLE public.email_otps
    ADD CONSTRAINT ck_email_otps_token_state
        CHECK (
            (
                verification_token_hash IS NULL
                AND verification_token_expires_at IS NULL
                AND verification_token_consumed_at IS NULL
            )
            OR
            (
                verification_token_hash IS NOT NULL
                AND verification_token_expires_at IS NOT NULL
                AND verified_at IS NOT NULL
                AND verification_token_expires_at > verified_at
                AND (
                    verification_token_consumed_at IS NULL
                    OR verification_token_consumed_at >= verified_at
                )
            )
        );

-- Support resend cooldown and request rate limiting.

CREATE INDEX idx_email_otps_email_created_at
    ON public.email_otps (email, created_at DESC);

-- Allow only one non-invalidated, unconsumed challenge per email.

CREATE UNIQUE INDEX uq_email_otps_current_challenge
    ON public.email_otps (email)
    WHERE invalidated_at IS NULL
      AND verification_token_consumed_at IS NULL;

-- Serialize OTP and registration operations for each email,
-- including the first request when no challenge exists.

CREATE TABLE public.customer_email_otp_locks (
    email varchar(254) PRIMARY KEY,
    CONSTRAINT ck_customer_email_otp_lock_normalized
        CHECK (
            email <> ''
            AND email = lower(btrim(email))
        )
);

-- Support normalized customer email lookups.
-- Do not impose uniqueness until existing deployment data
-- has been checked for duplicate email addresses.

CREATE INDEX idx_customers_normalized_email
    ON public.customers (lower(btrim(email)));
