-- Establish verified customer ownership for customer-specific modules.
-- Existing records remain unlinked until explicitly reconciled.

-- =====================================================
-- WALLET TRANSACTIONS
-- =====================================================

ALTER TABLE public.wallet_transactions
    ADD COLUMN customer_id VARCHAR(255);

ALTER TABLE public.wallet_transactions
    ADD CONSTRAINT fk_wallet_customer
    FOREIGN KEY (customer_id)
    REFERENCES public.customers(id)
    ON DELETE RESTRICT;

CREATE INDEX idx_wallet_customer_id
    ON public.wallet_transactions(customer_id, id);

ALTER TABLE public.wallet_transactions
    ADD CONSTRAINT chk_owned_wallet_transaction
    CHECK (
        customer_id IS NULL
        OR (
            customer_key = customer_id
            AND amount > 0
            AND amount < 'Infinity'::numeric
            AND type IN ('CREDIT', 'DEBIT')
            AND length(btrim(description)) > 0
        )
    );

-- =====================================================
-- SUBSCRIPTIONS
-- =====================================================

ALTER TABLE public.subscriptions
    ADD COLUMN customer_id VARCHAR(255);

ALTER TABLE public.subscriptions
    ADD CONSTRAINT fk_subscription_customer
    FOREIGN KEY (customer_id)
    REFERENCES public.customers(id)
    ON DELETE RESTRICT;

CREATE INDEX idx_subscription_customer_id
    ON public.subscriptions(customer_id, id);

ALTER TABLE public.subscriptions
    ADD CONSTRAINT chk_owned_subscription
    CHECK (
        customer_id IS NULL
        OR (
            customer_key = customer_id
            AND product_id > 0
            AND length(btrim(product_name)) > 0
            AND quantity BETWEEN 1 AND 100
            AND price > 0
            AND price < 'Infinity'::numeric
            AND frequency IN (
                'DAILY',
                'ALTERNATE',
                'WEEKLY'
            )
            AND status IN (
                'ACTIVE',
                'PAUSED',
                'CANCELLED'
            )
            AND created_at IS NOT NULL
        )
    );

-- =====================================================
-- REFERRALS
-- =====================================================

ALTER TABLE public.referrals
    ADD COLUMN referrer_customer_id VARCHAR(255);

ALTER TABLE public.referrals
    ADD CONSTRAINT fk_referral_customer
    FOREIGN KEY (referrer_customer_id)
    REFERENCES public.customers(id)
    ON DELETE RESTRICT;

CREATE INDEX idx_referral_customer_id
    ON public.referrals(referrer_customer_id, id);

ALTER TABLE public.referrals
    ADD CONSTRAINT chk_owned_referral
    CHECK (
        referrer_customer_id IS NULL
        OR (
            referrer_key = referrer_customer_id
            AND length(btrim(referral_code)) > 0
            AND status IN ('PENDING', 'SUCCESS')
        )
    );

-- =====================================================
-- NOTIFICATIONS
-- =====================================================

ALTER TABLE public.notifications
    ADD COLUMN customer_id VARCHAR(255);

ALTER TABLE public.notifications
    ADD CONSTRAINT fk_notification_customer
    FOREIGN KEY (customer_id)
    REFERENCES public.customers(id)
    ON DELETE CASCADE;

CREATE INDEX idx_notification_customer_id
    ON public.notifications(customer_id, id);

ALTER TABLE public.notifications
    ADD CONSTRAINT chk_owned_notification
    CHECK (
        customer_id IS NULL
        OR (
            customer_key = customer_id
            AND length(btrim(title)) > 0
            AND length(btrim(message)) > 0
        )
    );


-- Preserve the selected product variant for future deliveries.

ALTER TABLE public.subscriptions
    ADD COLUMN pack_size VARCHAR(255);

ALTER TABLE public.subscriptions
    ADD CONSTRAINT chk_owned_subscription_pack_size
    CHECK (
        customer_id IS NULL
        OR (
            pack_size IS NOT NULL
            AND length(btrim(pack_size)) > 0
        )
    );
