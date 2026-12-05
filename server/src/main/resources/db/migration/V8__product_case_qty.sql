-- Bottles / pouches are sold by the case (carton). case_qty = units in one case.
-- default_rate remains the full case price. Per-bottle = default_rate / case_qty.
ALTER TABLE products
  ADD COLUMN case_qty INT NULL AFTER default_rate;

-- Typical Indian packaged-water case packs (admin can edit later).
UPDATE products SET case_qty = 12 WHERE code = 'l1' AND case_qty IS NULL;
UPDATE products SET case_qty = 9 WHERE code = 'l2' AND case_qty IS NULL;
UPDATE products SET case_qty = 24 WHERE code IN ('ml500', 'ml250') AND case_qty IS NULL;
UPDATE products SET case_qty = 50 WHERE code = 'pouch' AND case_qty IS NULL;
