ALTER TABLE orders
  ADD COLUMN advance_paid DECIMAL(12,2) NOT NULL DEFAULT 0 AFTER scheduled_at,
  ADD COLUMN advance_payment_mode VARCHAR(20) NULL AFTER advance_paid;
