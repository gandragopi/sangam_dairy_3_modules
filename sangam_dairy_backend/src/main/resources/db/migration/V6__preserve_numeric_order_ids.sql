DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM orders
        WHERE legacy_order_id ~ '^[+-]?[0-9]+$'
          AND (
              legacy_order_id::numeric < -9223372036854775808
              OR legacy_order_id::numeric > 9223372036854775807
          )
    ) THEN
        RAISE EXCEPTION 'Migration stopped: numeric ID exceeds BIGINT range';
    END IF;

    IF EXISTS (
        SELECT legacy_order_id::numeric
        FROM orders
        WHERE legacy_order_id ~ '^[+-]?[0-9]+$'
        GROUP BY legacy_order_id::numeric
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Migration stopped: duplicate numeric IDs';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE contype = 'f'
          AND confrelid = 'orders'::regclass
          AND conrelid <> 'order_items'::regclass
    ) THEN
        RAISE EXCEPTION 'Migration stopped: another table references orders';
    END IF;
END $$;

CREATE TEMP TABLE order_id_remap (
    old_id BIGINT PRIMARY KEY,
    new_id BIGINT NOT NULL UNIQUE
) ON COMMIT DROP;

INSERT INTO order_id_remap (old_id, new_id)
SELECT id, legacy_order_id::numeric::bigint
FROM orders
WHERE legacy_order_id ~ '^[+-]?[0-9]+$';

DO $$
DECLARE
    base_id NUMERIC;
BEGIN
    SELECT GREATEST(COALESCE(MAX(new_id), 0), 0)
    INTO base_id
    FROM order_id_remap;

    IF base_id + (
        SELECT COUNT(*)
        FROM orders
        WHERE legacy_order_id IS NULL
           OR legacy_order_id !~ '^[+-]?[0-9]+$'
    ) > 9223372036854775807 THEN
        RAISE EXCEPTION 'Migration stopped: BIGINT ID capacity exceeded';
    END IF;
END $$;

WITH base AS (
    SELECT GREATEST(COALESCE(MAX(new_id), 0), 0)::NUMERIC AS max_id
    FROM order_id_remap
),
other_orders AS (
    SELECT id,
           ROW_NUMBER() OVER (ORDER BY id) AS row_num
    FROM orders
    WHERE legacy_order_id IS NULL
       OR legacy_order_id !~ '^[+-]?[0-9]+$'
)
INSERT INTO order_id_remap (old_id, new_id)
SELECT other_orders.id,
       (base.max_id + other_orders.row_num)::BIGINT
FROM other_orders
CROSS JOIN base;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM order_items oi
        LEFT JOIN order_id_remap m ON oi.order_id = m.old_id
        WHERE m.old_id IS NULL
    ) THEN
        RAISE EXCEPTION 'Migration stopped: order item mapping failed';
    END IF;
END $$;

ALTER TABLE order_items
DROP CONSTRAINT IF EXISTS fk_order_items_order;

UPDATE order_items oi
SET order_id = m.new_id
FROM order_id_remap m
WHERE oi.order_id = m.old_id;

ALTER TABLE orders
DROP CONSTRAINT orders_pkey;

UPDATE orders o
SET id = m.new_id
FROM order_id_remap m
WHERE o.id = m.old_id;

ALTER TABLE orders
ADD CONSTRAINT orders_pkey PRIMARY KEY (id);

ALTER TABLE order_items
ADD CONSTRAINT fk_order_items_order
FOREIGN KEY (order_id)
REFERENCES orders(id)
ON DELETE CASCADE;

SELECT setval(
    pg_get_serial_sequence('orders', 'id'),
    GREATEST(COALESCE(MAX(id), 0), 1),
    COALESCE(MAX(id), 0) >= 1
)
FROM orders;
