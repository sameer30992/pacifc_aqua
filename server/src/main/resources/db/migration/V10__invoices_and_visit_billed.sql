-- Persist generated tax invoices and mark P&S (visit) rows as billed.

CREATE TABLE invoices (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  invoice_no      VARCHAR(32)  NOT NULL,
  customer_id     BIGINT       NOT NULL,
  invoice_at      DATETIME(3)  NOT NULL,
  period_label    VARCHAR(120) NOT NULL,
  years_json      VARCHAR(120) NOT NULL,
  months_json     VARCHAR(80)  NOT NULL,
  previous_balance DECIMAL(12,2) NOT NULL DEFAULT 0,
  amount_total    DECIMAL(12,2) NOT NULL DEFAULT 0,
  amount_paid     DECIMAL(12,2) NOT NULL DEFAULT 0,
  balance_due     DECIMAL(12,2) NOT NULL DEFAULT 0,
  amount_in_words VARCHAR(255) NOT NULL,
  created_by      BIGINT       NULL,
  created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_invoices_invoice_no (invoice_no),
  KEY idx_invoices_customer_at (customer_id, invoice_at),
  CONSTRAINT fk_invoices_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
  CONSTRAINT fk_invoices_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE invoice_lines (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  invoice_id      BIGINT        NOT NULL,
  line_no         INT           NOT NULL,
  hsn             VARCHAR(16)   NOT NULL DEFAULT '2201',
  description     VARCHAR(120)  NOT NULL,
  qty             INT           NOT NULL DEFAULT 0,
  rate            DECIMAL(12,2) NOT NULL DEFAULT 0,
  amount          DECIMAL(12,2) NOT NULL DEFAULT 0,
  CONSTRAINT fk_invoice_lines_invoice FOREIGN KEY (invoice_id) REFERENCES invoices(id) ON DELETE CASCADE,
  KEY idx_invoice_lines_invoice (invoice_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE visits
  ADD COLUMN billed_invoice_id BIGINT NULL AFTER plant_trip_id,
  ADD KEY idx_visits_billed_invoice (billed_invoice_id),
  ADD CONSTRAINT fk_visits_billed_invoice
    FOREIGN KEY (billed_invoice_id) REFERENCES invoices(id) ON DELETE SET NULL;
