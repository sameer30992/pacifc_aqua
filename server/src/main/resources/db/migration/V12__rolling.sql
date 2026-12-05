-- Rolling: Standard Daily + New Orders, crew, sessions, customer daily lines

CREATE TABLE rollings (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  name          VARCHAR(120) NOT NULL,
  type          VARCHAR(20)  NOT NULL,
  repeat_daily  TINYINT(1)   NOT NULL DEFAULT 0,
  for_date      DATE         NULL,
  active        TINYINT(1)   NOT NULL DEFAULT 1,
  created_at    TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  INDEX idx_rollings_type (type),
  INDEX idx_rollings_for_date (for_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE rolling_stops (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  rolling_id   BIGINT NOT NULL,
  customer_id  BIGINT NOT NULL,
  sort_order   INT    NOT NULL DEFAULT 0,
  CONSTRAINT fk_rolling_stops_rolling FOREIGN KEY (rolling_id) REFERENCES rollings (id) ON DELETE CASCADE,
  CONSTRAINT fk_rolling_stops_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
  UNIQUE KEY uq_rolling_customer (rolling_id, customer_id),
  INDEX idx_rolling_stops_order (rolling_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE rolling_crew (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  rolling_id      BIGINT NOT NULL,
  effective_date  DATE   NULL COMMENT 'NULL = default crew for Standard Daily',
  driver_user_id  BIGINT NOT NULL,
  helper_user_id  BIGINT NULL,
  CONSTRAINT fk_rolling_crew_rolling FOREIGN KEY (rolling_id) REFERENCES rollings (id) ON DELETE CASCADE,
  CONSTRAINT fk_rolling_crew_driver FOREIGN KEY (driver_user_id) REFERENCES users (id),
  CONSTRAINT fk_rolling_crew_helper FOREIGN KEY (helper_user_id) REFERENCES users (id),
  UNIQUE KEY uq_rolling_crew_day (rolling_id, effective_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE customer_daily_lines (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  customer_id  BIGINT NOT NULL,
  product_id   BIGINT NOT NULL,
  qty          INT    NOT NULL DEFAULT 1,
  CONSTRAINT fk_cust_daily_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
  CONSTRAINT fk_cust_daily_product FOREIGN KEY (product_id) REFERENCES products (id),
  UNIQUE KEY uq_cust_daily_product (customer_id, product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE rolling_sessions (
  id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
  rolling_id         BIGINT       NOT NULL,
  session_date       DATE         NOT NULL,
  status             VARCHAR(20)  NOT NULL DEFAULT 'LOADED',
  started_at         TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  closed_at          TIMESTAMP(3) NULL,
  notes              VARCHAR(500) NULL,
  load_lock_user_id  BIGINT       NULL,
  load_lock_held_at  TIMESTAMP(3) NULL,
  created_at         TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_rolling_sessions_rolling FOREIGN KEY (rolling_id) REFERENCES rollings (id),
  CONSTRAINT fk_rolling_sessions_lock_user FOREIGN KEY (load_lock_user_id) REFERENCES users (id),
  UNIQUE KEY uq_rolling_session_day (rolling_id, session_date),
  INDEX idx_rolling_sessions_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE rolling_session_lines (
  id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
  session_id         BIGINT NOT NULL,
  product_id         BIGINT NOT NULL,
  qty_lifted         INT    NOT NULL DEFAULT 0,
  qty_delivered      INT    NOT NULL DEFAULT 0,
  qty_returned_full  INT    NOT NULL DEFAULT 0,
  qty_empties        INT    NOT NULL DEFAULT 0,
  variance_note      VARCHAR(500) NULL,
  CONSTRAINT fk_rsl_session FOREIGN KEY (session_id) REFERENCES rolling_sessions (id) ON DELETE CASCADE,
  CONSTRAINT fk_rsl_product FOREIGN KEY (product_id) REFERENCES products (id),
  UNIQUE KEY uq_rsl_product (session_id, product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE visits
  ADD COLUMN rolling_id BIGINT NULL AFTER plant_trip_id,
  ADD COLUMN rolling_session_id BIGINT NULL AFTER rolling_id,
  ADD INDEX idx_visits_rolling (rolling_id),
  ADD INDEX idx_visits_rolling_session (rolling_session_id);

ALTER TABLE visits
  ADD CONSTRAINT fk_visits_rolling FOREIGN KEY (rolling_id) REFERENCES rollings (id),
  ADD CONSTRAINT fk_visits_rolling_session FOREIGN KEY (rolling_session_id) REFERENCES rolling_sessions (id);
