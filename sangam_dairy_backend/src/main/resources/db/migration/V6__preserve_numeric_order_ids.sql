
DO $$
DECLARE
    min_id NUMERIC;
    remap_count BIGINT;
BEGIN
    -- Validate numeric legacy IDs fit BIGINT.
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

    -- Prevent duplicate numeric legacy IDs.
    IF EXISTS (
        SELECT 1
        FROM orders
        WHERE legacy_order_id ~ '^[+-]?[0-9]+$'
        GROUP BY legacy_order_id::numeric
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Migration stopped: duplicate numeric IDs';
    END IF;

    -- Do not overwrite IDs belonging to non-numeric/NULL legacy orders.
    IF EXISTS (
        SELECT 1
        FROM orders n
        JOIN orders p
          ON p.id = n.legacy_order_id::numeric::bigint
        WHERE n.legacy_order_id ~ '^[+-]?[0-9]+$'
          AND p.id <> n.id
          AND (
              p.legacy_order_id IS NULL
              OR p.legacy_order_id !~ '^[+-]?[0-9]+$'
          )
    ) THEN
        RAISE EXCEPTION
            'Migration stopped: numeric legacy ID conflicts with an existing preserved order ID';
    END IF;

    -- Stop if another table has an FK to orders.
    IF EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE contype = 'f'
          AND confrelid = 'orders'::regclass
          AND conrelid <> 'order_items'::regclass
    ) THEN
        RAISE EXCEPTION
            'Migration stopped: another table references orders';
    END IF;

    -- Validate order item references.
    IF EXISTS (
        SELECT 1
        FROM order_items oi
        LEFT JOIN orders o ON o.id = oi.order_id
        WHERE o.id IS NULL
    ) THEN
        RAISE EXCEPTION 'Migration stopped: orphan order items found';
    END IF;

    -- Calculate safe temporary IDs below all current and target IDs.
    SELECT MIN(value)
    INTO min_id
    FROM (
        SELECT id::numeric AS value FROM orders
        UNION ALL
        SELECT legacy_order_id::numeric
        FROM orders
        WHERE legacy_order_id ~ '^[+-]?[0-9]+$'
    ) all_ids;

    min_id := COALESCE(min_id, 0);

    SELECT COUNT(*)
    INTO remap_count
    FROM orders
    WHERE legacy_order_id ~ '^[+-]?[0-9]+$';

    IF min_id - remap_count < -9223372036854775808 THEN
        RAISE EXCEPTION
            'Migration stopped: no safe temporary BIGINT IDs available';
    END IF;
END $$;

CREATE TEMP TABLE order_id_remap (
    old_id BIGINT PRIMARY KEY,
    new_id BIGINT NOT NULL UNIQUE,
    temp_id BIGINT NOT NULL UNIQUE
) ON COMMIT DROP;

INSERT INTO order_id_remap (old_id, new_id, temp_id)
WITH numeric_orders AS (
    SELECT
        id,
        legacy_order_id::numeric::bigint AS new_id,
        ROW_NUMBER() OVER (ORDER BY id) AS rn
    FROM orders
    WHERE legacy_order_id ~ '^[+-]?[0-9]+$'
),
bounds AS (
    SELECT COALESCE(MIN(value), 0) AS min_id
    FROM (
        SELECT id::numeric AS value FROM orders
        UNION ALL
        SELECT legacy_order_id::numeric
        FROM orders
        WHERE legacy_order_id ~ '^[+-]?[0-9]+$'
    ) all_ids
)
SELECT
    n.id,
    n.new_id,
    (b.min_id - n.rn)::bigint
FROM numeric_orders n
CROSS JOIN bounds b;

-- Drop the order items FK during ID staging.
ALTER TABLE order_items
DROP CONSTRAINT IF EXISTS fk_order_items_order;

-- Stage order item references first.
UPDATE order_items oi
SET order_id = m.temp_id
FROM order_id_remap m
WHERE oi.order_id = m.old_id;

-- Move orders to temporary IDs to avoid primary-key collisions.
UPDATE orders o
SET id = m.temp_id
FROM order_id_remap m
WHERE o.id = m.old_id;

-- Assign final numeric legacy IDs.
UPDATE orders o
SET id = m.new_id
FROM order_id_remap m
WHERE o.id = m.temp_id;

-- Restore order item references to final IDs.
UPDATE order_items oi
SET order_id = m.new_id
FROM order_id_remap m
WHERE oi.order_id = m.temp_id;

-- Restore foreign key.
ALTER TABLE order_items
ADD CONSTRAINT fk_order_items_order
FOREIGN KEY (order_id)
REFERENCES orders(id)
ON DELETE CASCADE;

-- Synchronize identity sequence.
SELECT setval(
    pg_get_serial_sequence('orders', 'id'),
    GREATEST(COALESCE(MAX(id), 0), 1),
    COALESCE(MAX(id), 0) >= 1
)
FROM orders;
