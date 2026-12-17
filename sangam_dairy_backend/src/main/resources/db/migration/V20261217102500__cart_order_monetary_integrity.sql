-- Strengthen monetary integrity without changing column types.
-- Preserve nullable legacy customer ownership associations.
-- Existing invalid records cause migration failure.

SET LOCAL lock_timeout = '10s';

ALTER TABLE public.cart_items
    ADD CONSTRAINT ck_owned_cart_price_positive_finite
    CHECK (
        customer_id IS NULL
        OR (
            price > 0
            AND price < 'Infinity'::numeric
        )
    );

ALTER TABLE public.orders
    ADD CONSTRAINT ck_owned_order_total_positive_finite
    CHECK (
        customer_id IS NULL
        OR (
            total_amount > 0
            AND total_amount < 'Infinity'::double precision
        )
    );

ALTER TABLE public.order_items
    ADD CONSTRAINT ck_order_item_price_positive_finite
    CHECK (
        price > 0
        AND price < 'Infinity'::numeric
    ),
    ADD CONSTRAINT ck_order_item_quantity_positive
    CHECK (
        quantity > 0
    );
