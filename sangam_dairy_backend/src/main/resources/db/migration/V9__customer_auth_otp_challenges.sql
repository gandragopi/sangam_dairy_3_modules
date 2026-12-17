-- Unified customer authentication OTP challenges.
-- Supports email and mobile registration, login and recovery.
-- Never store plaintext OTPs or verification tokens.

CREATE TABLE public.customer_auth_otp_challenges (

    challenge_id uuid PRIMARY KEY,

    customer_id varchar(255),

    channel varchar(10) NOT NULL,

    purpose varchar(30) NOT NULL,

    destination varchar(254) NOT NULL,

    otp_hash varchar(64) NOT NULL,

    delivery_status varchar(20) NOT NULL DEFAULT 'PENDING',

    failed_attempts integer NOT NULL DEFAULT 0,

    max_attempts integer NOT NULL DEFAULT 5,

    created_at timestamp(6) with time zone NOT NULL,

    expires_at timestamp(6) with time zone NOT NULL,

    resend_available_at timestamp(6) with time zone NOT NULL,

    delivered_at timestamp(6) with time zone,

    verified_at timestamp(6) with time zone,

    invalidated_at timestamp(6) with time zone,

    verification_token_hash varchar(64),

    verification_token_expires_at timestamp(6) with time zone,

    consumed_at timestamp(6) with time zone,

    CONSTRAINT fk_customer_auth_otp_customer
        FOREIGN KEY (customer_id)
        REFERENCES public.customers(id)
        ON DELETE CASCADE,

    CONSTRAINT ck_customer_auth_otp_channel
        CHECK (channel IN ('EMAIL', 'MOBILE')),

    CONSTRAINT ck_customer_auth_otp_purpose
        CHECK (
            purpose IN (
                'EMAIL_REGISTRATION',
                'MOBILE_REGISTRATION',
                'EMAIL_LOGIN',
                'MOBILE_LOGIN',
                'PASSWORD_RESET'
            )
        ),

    CONSTRAINT ck_customer_auth_otp_channel_purpose
        CHECK (
            (
                channel = 'EMAIL'
                AND purpose IN (
                    'EMAIL_REGISTRATION',
                    'EMAIL_LOGIN',
                    'PASSWORD_RESET'
                )
            )
            OR
            (
                channel = 'MOBILE'
                AND purpose IN (
                    'MOBILE_REGISTRATION',
                    'MOBILE_LOGIN',
                    'PASSWORD_RESET'
                )
            )
        ),

    CONSTRAINT ck_customer_auth_otp_identity
        CHECK (
            (
                purpose IN (
                    'EMAIL_REGISTRATION',
                    'MOBILE_REGISTRATION'
                )
                AND customer_id IS NULL
            )
            OR
            (
                purpose IN (
                    'EMAIL_LOGIN',
                    'MOBILE_LOGIN',
                    'PASSWORD_RESET'
                )
                AND customer_id IS NOT NULL
                AND btrim(customer_id) <> ''
            )
        ),

    CONSTRAINT ck_customer_auth_otp_destination
        CHECK (
            (
                channel = 'EMAIL'
                AND destination = lower(btrim(destination))
                AND destination ~ '^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+[.][A-Za-z]{2,}$'
            )
            OR
            (
                channel = 'MOBILE'
                AND destination ~ '^[+]91[6-9][0-9]{9}$'
            )
        ),

    CONSTRAINT ck_customer_auth_otp_hash
        CHECK (otp_hash ~ '^[0-9a-f]{64}$'),

    CONSTRAINT ck_customer_auth_otp_attempts
        CHECK (
            max_attempts BETWEEN 1 AND 5
            AND failed_attempts BETWEEN 0 AND max_attempts
        ),

    CONSTRAINT ck_customer_auth_otp_expiry
        CHECK (
            expires_at > created_at
            AND expires_at <= created_at + interval '5 minutes'
            AND resend_available_at >= created_at
            AND resend_available_at < expires_at
        ),

    CONSTRAINT ck_customer_auth_otp_delivery
        CHECK (
            (
                delivery_status = 'PENDING'
                AND delivered_at IS NULL
            )
            OR
            (
                delivery_status = 'DELIVERED'
                AND delivered_at IS NOT NULL
                AND delivered_at >= created_at
                AND delivered_at < expires_at
            )
            OR
            (
                delivery_status = 'FAILED'
                AND delivered_at IS NULL
                AND invalidated_at IS NOT NULL
            )
        ),

    CONSTRAINT ck_customer_auth_otp_verification
        CHECK (
            verified_at IS NULL
            OR
            (
                delivery_status = 'DELIVERED'
                AND delivered_at IS NOT NULL
                AND verified_at >= delivered_at
                AND verified_at < expires_at
                AND failed_attempts < max_attempts
            )
        ),

    CONSTRAINT ck_customer_auth_otp_invalidation
        CHECK (
            invalidated_at IS NULL
            OR invalidated_at >= created_at
        ),

    CONSTRAINT ck_customer_auth_otp_token_state
        CHECK (
            (
                verification_token_hash IS NULL
                AND verification_token_expires_at IS NULL
            )
            OR
            (
                verification_token_hash IS NOT NULL
                AND verification_token_hash ~ '^[0-9a-f]{64}$'
                AND verification_token_expires_at IS NOT NULL
                AND verified_at IS NOT NULL
                AND verification_token_expires_at > verified_at
                AND verification_token_expires_at
                    <= verified_at + interval '10 minutes'
            )
        ),

    CONSTRAINT ck_customer_auth_otp_consumption
        CHECK (
            consumed_at IS NULL
            OR
            (
                verified_at IS NOT NULL
                AND consumed_at >= verified_at
                AND (
                    invalidated_at IS NULL
                    OR consumed_at <= invalidated_at
                )
                AND (
                    (
                        verification_token_hash IS NULL
                        AND consumed_at < expires_at
                    )
                    OR
                    (
                        verification_token_hash IS NOT NULL
                        AND consumed_at
                            < verification_token_expires_at
                    )
                )
            )
        )
);

-- Support destination-based cooldown and rate limiting.

CREATE INDEX idx_customer_auth_otp_destination_created
    ON public.customer_auth_otp_challenges
        (channel, destination, created_at DESC);

-- Support account-based authentication rate limiting.

CREATE INDEX idx_customer_auth_otp_customer_created
    ON public.customer_auth_otp_challenges
        (customer_id, created_at DESC);

-- Support expired challenge cleanup.

CREATE INDEX idx_customer_auth_otp_expiry
    ON public.customer_auth_otp_challenges
        (expires_at);

-- Allow only one outstanding challenge for each
-- channel, destination and authentication purpose.
-- Expired challenges must be invalidated before replacement.

CREATE UNIQUE INDEX uq_customer_auth_otp_current
    ON public.customer_auth_otp_challenges
        (channel, destination, purpose)
    WHERE invalidated_at IS NULL
      AND consumed_at IS NULL;

-- Serialize authentication operations for each destination,
-- including requests where no previous challenge exists.

CREATE TABLE public.customer_auth_otp_locks (

    channel varchar(10) NOT NULL,

    destination varchar(254) NOT NULL,

    PRIMARY KEY (channel, destination),

    CONSTRAINT ck_customer_auth_otp_lock_destination
        CHECK (
            (
                channel = 'EMAIL'
                AND destination = lower(btrim(destination))
                AND destination ~ '^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+[.][A-Za-z]{2,}$'
            )
            OR
            (
                channel = 'MOBILE'
                AND destination ~ '^[+]91[6-9][0-9]{9}$'
            )
        )
);
