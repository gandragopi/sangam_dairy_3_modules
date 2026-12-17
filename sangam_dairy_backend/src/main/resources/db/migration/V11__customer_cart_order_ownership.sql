-- Explicit ownership for authenticated customer carts.
-- Historical cart records remain unassigned.

ALTER TABLE public.cart_items
    ADD COLUMN customer_id VARCHAR(255);

ALTER TABLE public.cart_items
    ADD CONSTRAINT fk_cart_items_customer
    FOREIGN KEY (customer_id)
    REFERENCES public.customers(id)
    ON DELETE CASCADE;

ALTER TABLE public.cart_items
    ADD CONSTRAINT chk_owned_cart_item
    CHECK (
        customer_id IS NULL
        OR (
            cart_key = customer_id
            AND product_id > 0
            AND pack_size IS NOT NULL
            AND LENGTH(TRIM(pack_size)) > 0
            AND quantity BETWEEN 1 AND 100
            AND price > 0
        )
    );

CREATE INDEX idx_cart_items_customer_id
    ON public.cart_items(customer_id)
    WHERE customer_id IS NOT NULL;

CREATE UNIQUE INDEX uq_owned_cart_product_pack
    ON public.cart_items(
        customer_id,
        product_id,
        pack_size
    )
    WHERE customer_id IS NOT NULL;


-- Explicit ownership for authenticated customer orders.
-- Historical orders remain unassigned.

ALTER TABLE public.orders
    ADD COLUMN customer_id VARCHAR(255);

ALTER TABLE public.orders
    ADD CONSTRAINT fk_orders_customer
    FOREIGN KEY (customer_id)
    REFERENCES public.customers(id)
    ON DELETE RESTRICT;

CREATE INDEX idx_orders_customer_id
    ON public.orders(customer_id, id)
    WHERE customer_id IS NOT NULL;

ALTER TABLE public.orders
    ADD CONSTRAINT chk_owned_order_key
    CHECK (
        customer_id IS NULL
        OR order_key ~
            '^ORD-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
    );

CREATE UNIQUE INDEX uq_owned_order_key
    ON public.orders(order_key)
    WHERE customer_id IS NOT NULL;