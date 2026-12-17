CREATE TABLE public.customer_password_login_attempts (

    customer_id VARCHAR(255) PRIMARY KEY,

    failed_attempts INTEGER NOT NULL DEFAULT 0,

    window_started_at TIMESTAMP(6) WITH TIME ZONE,

    last_failed_at TIMESTAMP(6) WITH TIME ZONE,

    locked_until TIMESTAMP(6) WITH TIME ZONE,

    updated_at TIMESTAMP(6) WITH TIME ZONE
        NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_customer_password_login_account
        FOREIGN KEY (customer_id)
        REFERENCES public.customers (id)
        ON DELETE CASCADE,

    CONSTRAINT ck_customer_password_login_attempts
        CHECK (
            failed_attempts BETWEEN 0 AND 5
        ),

    CONSTRAINT ck_customer_password_login_state
        CHECK (
            (
                failed_attempts = 0
                AND window_started_at IS NULL
                AND last_failed_at IS NULL
                AND locked_until IS NULL
            )
            OR
            (
                failed_attempts BETWEEN 1 AND 4
                AND window_started_at IS NOT NULL
                AND last_failed_at IS NOT NULL
                AND locked_until IS NULL
            )
            OR
            (
                failed_attempts = 5
                AND window_started_at IS NOT NULL
                AND last_failed_at IS NOT NULL
                AND locked_until IS NOT NULL
            )
        ),

    CONSTRAINT ck_customer_password_login_window
        CHECK (
            last_failed_at IS NULL
            OR (
                window_started_at IS NOT NULL
                AND last_failed_at >= window_started_at
                AND last_failed_at <
                    window_started_at + INTERVAL '15 minutes'
            )
        ),

    CONSTRAINT ck_customer_password_login_lock
        CHECK (
            locked_until IS NULL
            OR (
                last_failed_at IS NOT NULL
                AND locked_until =
                    last_failed_at + INTERVAL '15 minutes'
            )
        ),

    CONSTRAINT ck_customer_password_login_updated
        CHECK (
            last_failed_at IS NULL
            OR updated_at >= last_failed_at
        )
);
