-- Buy price + FIFO purchase layers for P&S margin (income − COGS of sold units).
ALTER TABLE products
  ADD COLUMN cost_rate DECIMAL(12, 2) NOT NULL DEFAULT 0 AFTER case_qty;

ALTER TABLE visit_lines
  ADD COLUMN cogs_snap DECIMAL(12, 2) NOT NULL DEFAULT 0 AFTER line_amount;

CREATE TABLE stock_purchases (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  product_id BIGINT NOT NULL,
  source VARCHAR(20) NOT NULL,
  qty INT NOT NULL,
  qty_remaining INT NOT NULL,
  unit_cost DECIMAL(12, 2) NOT NULL,
  amount_paid DECIMAL(12, 2) NOT NULL,
  purchased_at DATETIME(6) NOT NULL,
  note VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_stock_purchases_product FOREIGN KEY (product_id) REFERENCES products (id)
);

CREATE INDEX idx_stock_purchases_fifo ON stock_purchases (product_id, purchased_at, id);
CREATE INDEX idx_stock_purchases_period ON stock_purchases (purchased_at, source);

-- Opening layers so existing stock can be consumed (buy price 0 until admin sets it).
INSERT INTO stock_purchases (product_id, source, qty, qty_remaining, unit_cost, amount_paid, purchased_at, note, created_at)
SELECT
  p.id,
  'OPENING',
  p.stock,
  p.stock,
  p.cost_rate,
  ROUND(p.stock * p.cost_rate, 2),
  COALESCE(p.created_at, CURRENT_TIMESTAMP(6)),
  'Opening stock',
  CURRENT_TIMESTAMP(6)
FROM products p
WHERE p.stock > 0;
