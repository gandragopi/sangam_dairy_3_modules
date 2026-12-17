-- Enforce product identity and integrity without modifying
-- or deleting existing product records.

LOCK TABLE public.products IN ACCESS EXCLUSIVE MODE;

-- Require nonblank product names.

ALTER TABLE public.products
    ADD CONSTRAINT ck_products_name_not_blank
    CHECK (
        btrim(
            name,
            ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)
        ) <> ''
    );

-- Require nonblank product categories.

ALTER TABLE public.products
    ADD CONSTRAINT ck_products_category_not_blank
    CHECK (
        btrim(
            category,
            ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)
        ) <> ''
    );

-- Require positive and finite prices.

ALTER TABLE public.products
    ADD CONSTRAINT ck_products_price_positive_finite
    CHECK (
        price > 0
        AND price < 'Infinity'::double precision
    );

-- Preserve nullable legacy stock quantities,
-- but reject negative quantities.

ALTER TABLE public.products
    ADD CONSTRAINT ck_products_stock_non_negative
    CHECK (
        stock_quantity IS NULL
        OR stock_quantity >= 0
    );

-- Enforce case-insensitive normalized product identity.
-- NULL and empty pack sizes represent the same identity.
-- Inactive products retain their identity.

CREATE UNIQUE INDEX uq_products_normalized_identity
    ON public.products (
        lower(
            btrim(
                name,
                ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)
            )
        ),
        lower(
            btrim(
                category,
                ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)
            )
        ),
        lower(
            btrim(
                coalesce(pack_size, ''),
                ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)
            )
        )
    );
