-- FCM device tokens for field helpers (Android push)

CREATE TABLE device_push_tokens (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT       NOT NULL,
  token       VARCHAR(512) NOT NULL,
  platform    VARCHAR(20)  NOT NULL DEFAULT 'android',
  created_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_device_push_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  UNIQUE KEY uq_device_push_token (token),
  INDEX idx_device_push_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
