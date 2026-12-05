-- Per-order delivery location + scheduled datetime; helper assigned on delivery day
ALTER TABLE orders
  ADD COLUMN delivery_address VARCHAR(500) NULL AFTER notes,
  ADD COLUMN map_link VARCHAR(1000) NULL AFTER delivery_address,
  ADD COLUMN scheduled_at DATETIME(3) NULL AFTER map_link;

UPDATE orders SET scheduled_at = created_at WHERE scheduled_at IS NULL;

ALTER TABLE orders
  MODIFY COLUMN scheduled_at DATETIME(3) NOT NULL,
  MODIFY COLUMN helper_id BIGINT NULL;

ALTER TABLE orders
  ADD KEY idx_orders_scheduled_at (scheduled_at),
  ADD KEY idx_orders_scheduled_status (scheduled_at, status);
