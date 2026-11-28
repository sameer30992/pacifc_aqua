-- Enforce fixed string sizes (no unbounded TEXT/BLOB) and add search/filter indexes.
-- Truncate any oversized values before shrinking columns.

-- ── users ──────────────────────────────────────────────────────────────
UPDATE users SET name = LEFT(name, 120) WHERE CHAR_LENGTH(name) > 120;
UPDATE users SET phone = LEFT(phone, 20) WHERE phone IS NOT NULL AND CHAR_LENGTH(phone) > 20;
UPDATE users SET email = LEFT(email, 160) WHERE email IS NOT NULL AND CHAR_LENGTH(email) > 160;
UPDATE users SET password_hash = LEFT(password_hash, 100) WHERE CHAR_LENGTH(password_hash) > 100;
UPDATE users SET role = LEFT(role, 20) WHERE CHAR_LENGTH(role) > 20;
UPDATE users SET status = LEFT(status, 20) WHERE CHAR_LENGTH(status) > 20;
UPDATE users SET avatar_path = LEFT(avatar_path, 255) WHERE avatar_path IS NOT NULL AND CHAR_LENGTH(avatar_path) > 255;

ALTER TABLE users
  MODIFY COLUMN name          VARCHAR(120) NOT NULL,
  MODIFY COLUMN phone         VARCHAR(20)  NOT NULL,
  MODIFY COLUMN email         VARCHAR(160) NULL,
  MODIFY COLUMN password_hash VARCHAR(100) NOT NULL,
  MODIFY COLUMN role          VARCHAR(20)  NOT NULL,
  MODIFY COLUMN status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
  MODIFY COLUMN avatar_path   VARCHAR(255) NULL;

CREATE INDEX idx_users_name ON users (name);
CREATE INDEX idx_users_role_status ON users (role, status);
CREATE INDEX idx_users_status ON users (status);

-- ── customers ──────────────────────────────────────────────────────────
UPDATE customers SET name = LEFT(name, 160) WHERE CHAR_LENGTH(name) > 160;
UPDATE customers SET phone = LEFT(phone, 20) WHERE phone IS NOT NULL AND CHAR_LENGTH(phone) > 20;
UPDATE customers SET city_area = LEFT(city_area, 120) WHERE city_area IS NOT NULL AND CHAR_LENGTH(city_area) > 120;
UPDATE customers SET type = LEFT(type, 20) WHERE CHAR_LENGTH(type) > 20;
UPDATE customers SET card_no = LEFT(card_no, 40) WHERE card_no IS NOT NULL AND CHAR_LENGTH(card_no) > 40;
UPDATE customers SET notes = LEFT(notes, 500) WHERE notes IS NOT NULL AND CHAR_LENGTH(notes) > 500;
UPDATE customers SET avatar_path = LEFT(avatar_path, 255) WHERE avatar_path IS NOT NULL AND CHAR_LENGTH(avatar_path) > 255;
UPDATE customers SET status = LEFT(status, 20) WHERE CHAR_LENGTH(status) > 20;

ALTER TABLE customers
  MODIFY COLUMN name        VARCHAR(160) NOT NULL,
  MODIFY COLUMN phone       VARCHAR(20)  NULL,
  MODIFY COLUMN city_area   VARCHAR(120) NULL,
  MODIFY COLUMN type        VARCHAR(20)  NOT NULL DEFAULT 'RETAIL',
  MODIFY COLUMN card_no     VARCHAR(40)  NULL,
  MODIFY COLUMN notes       VARCHAR(500) NULL,
  MODIFY COLUMN avatar_path VARCHAR(255) NULL,
  MODIFY COLUMN status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE';

CREATE INDEX idx_customers_status_name ON customers (status, name);
CREATE INDEX idx_customers_status_updated ON customers (status, updated_at);
CREATE INDEX idx_customers_type ON customers (type);
CREATE INDEX idx_customers_city_area ON customers (city_area);
CREATE INDEX idx_customers_card_no ON customers (card_no);

-- ── products ───────────────────────────────────────────────────────────
UPDATE products SET code = LEFT(code, 40) WHERE CHAR_LENGTH(code) > 40;
UPDATE products SET name = LEFT(name, 120) WHERE CHAR_LENGTH(name) > 120;
UPDATE products SET category = LEFT(category, 60) WHERE CHAR_LENGTH(category) > 60;
UPDATE products SET unit = LEFT(unit, 40) WHERE CHAR_LENGTH(unit) > 40;
UPDATE products SET status = LEFT(status, 20) WHERE CHAR_LENGTH(status) > 20;
UPDATE products SET image_path = LEFT(image_path, 255) WHERE image_path IS NOT NULL AND CHAR_LENGTH(image_path) > 255;

ALTER TABLE products
  MODIFY COLUMN code       VARCHAR(40)  NOT NULL,
  MODIFY COLUMN name       VARCHAR(120) NOT NULL,
  MODIFY COLUMN category   VARCHAR(60)  NOT NULL,
  MODIFY COLUMN unit       VARCHAR(40)  NOT NULL,
  MODIFY COLUMN status     VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
  MODIFY COLUMN image_path VARCHAR(255) NULL;

CREATE INDEX idx_products_status_name ON products (status, name);
CREATE INDEX idx_products_category ON products (category);

-- ── visits ─────────────────────────────────────────────────────────────
UPDATE visits SET visit_no = LEFT(visit_no, 20) WHERE CHAR_LENGTH(visit_no) > 20;
UPDATE visits SET payment_mode = LEFT(payment_mode, 20) WHERE CHAR_LENGTH(payment_mode) > 20;
UPDATE visits SET payment_status = LEFT(payment_status, 20) WHERE CHAR_LENGTH(payment_status) > 20;
UPDATE visits SET remarks = LEFT(remarks, 500) WHERE remarks IS NOT NULL AND CHAR_LENGTH(remarks) > 500;
UPDATE visits SET status = LEFT(status, 20) WHERE CHAR_LENGTH(status) > 20;
UPDATE visits SET void_reason = LEFT(void_reason, 500) WHERE void_reason IS NOT NULL AND CHAR_LENGTH(void_reason) > 500;
UPDATE visits SET client_request_id = LEFT(client_request_id, 64)
  WHERE client_request_id IS NOT NULL AND CHAR_LENGTH(client_request_id) > 64;

ALTER TABLE visits
  MODIFY COLUMN visit_no          VARCHAR(20)  NOT NULL,
  MODIFY COLUMN payment_mode      VARCHAR(20)  NOT NULL DEFAULT 'CASH',
  MODIFY COLUMN payment_status    VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
  MODIFY COLUMN remarks           VARCHAR(500) NULL,
  MODIFY COLUMN status            VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
  MODIFY COLUMN void_reason       VARCHAR(500) NULL,
  MODIFY COLUMN client_request_id VARCHAR(64)  NULL;

CREATE INDEX idx_visits_payment_status ON visits (payment_status);
CREATE INDEX idx_visits_status ON visits (status);
CREATE INDEX idx_visits_at_payment ON visits (visit_at, payment_status);
CREATE INDEX idx_visits_customer_status ON visits (customer_id, status);
CREATE INDEX idx_visits_updated ON visits (updated_at);

-- ── visit_lines ────────────────────────────────────────────────────────
UPDATE visit_lines SET product_name_snap = LEFT(product_name_snap, 120)
  WHERE CHAR_LENGTH(product_name_snap) > 120;

ALTER TABLE visit_lines
  MODIFY COLUMN product_name_snap VARCHAR(120) NOT NULL;

CREATE INDEX idx_visit_lines_product ON visit_lines (product_id);

-- ── payments ───────────────────────────────────────────────────────────
UPDATE payments SET mode = LEFT(mode, 20) WHERE CHAR_LENGTH(mode) > 20;

ALTER TABLE payments
  MODIFY COLUMN mode VARCHAR(20) NOT NULL;

CREATE INDEX idx_payments_paid_at ON payments (paid_at);

-- ── orders ─────────────────────────────────────────────────────────────
UPDATE orders SET priority = LEFT(priority, 20) WHERE CHAR_LENGTH(priority) > 20;
UPDATE orders SET notes = LEFT(notes, 500) WHERE notes IS NOT NULL AND CHAR_LENGTH(notes) > 500;
UPDATE orders SET status = LEFT(status, 20) WHERE CHAR_LENGTH(status) > 20;

ALTER TABLE orders
  MODIFY COLUMN priority VARCHAR(20)  NOT NULL DEFAULT 'NORMAL',
  MODIFY COLUMN notes    VARCHAR(500) NULL,
  MODIFY COLUMN status   VARCHAR(20)  NOT NULL DEFAULT 'PENDING';

CREATE INDEX idx_orders_status_created ON orders (status, created_at);
CREATE INDEX idx_orders_customer ON orders (customer_id);
CREATE INDEX idx_orders_created ON orders (created_at);

-- ── order_lines ────────────────────────────────────────────────────────
CREATE INDEX idx_order_lines_product ON order_lines (product_id);

-- ── plant_trips ────────────────────────────────────────────────────────
UPDATE plant_trips SET status = LEFT(status, 20) WHERE CHAR_LENGTH(status) > 20;
UPDATE plant_trips SET notes = LEFT(notes, 500) WHERE notes IS NOT NULL AND CHAR_LENGTH(notes) > 500;

ALTER TABLE plant_trips
  MODIFY COLUMN status VARCHAR(20)  NOT NULL DEFAULT 'LOADED',
  MODIFY COLUMN notes  VARCHAR(500) NULL;

CREATE INDEX idx_plant_trips_helper_status ON plant_trips (helper_id, status);
CREATE INDEX idx_plant_trips_status ON plant_trips (status);

-- ── plant_trip_lines ───────────────────────────────────────────────────
UPDATE plant_trip_lines SET variance_note = LEFT(variance_note, 500)
  WHERE variance_note IS NOT NULL AND CHAR_LENGTH(variance_note) > 500;

ALTER TABLE plant_trip_lines
  MODIFY COLUMN variance_note VARCHAR(500) NULL;

CREATE INDEX idx_plant_trip_lines_product ON plant_trip_lines (product_id);

-- ── sequences ──────────────────────────────────────────────────────────
ALTER TABLE bill_sequences
  MODIFY COLUMN ym CHAR(7) NOT NULL;
