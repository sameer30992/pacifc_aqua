CREATE TABLE visit_audits (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  visit_id     BIGINT       NOT NULL,
  action       VARCHAR(20)  NOT NULL,
  actor_id     BIGINT       NULL,
  actor_name   VARCHAR(120) NULL,
  summary      VARCHAR(500) NULL,
  before_json  LONGTEXT     NULL,
  after_json   LONGTEXT     NULL,
  created_at   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_visit_audits_visit_at (visit_id, created_at),
  CONSTRAINT fk_visit_audits_visit FOREIGN KEY (visit_id) REFERENCES visits(id) ON DELETE CASCADE,
  CONSTRAINT fk_visit_audits_actor FOREIGN KEY (actor_id) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
