ALTER TABLE orders ALTER COLUMN legacy_order_id DROP NOT NULL;
ALTER TABLE order_items ALTER COLUMN legacy_order_id DROP NOT NULL;
