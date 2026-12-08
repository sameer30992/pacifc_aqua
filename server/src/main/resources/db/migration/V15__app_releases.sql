-- Field APK self-update: one active release per platform

CREATE TABLE app_releases (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  platform       VARCHAR(20)  NOT NULL,
  version_code   INT          NOT NULL,
  version_name   VARCHAR(40)  NOT NULL,
  apk_path       VARCHAR(255) NULL,
  force_update   TINYINT(1)   NOT NULL DEFAULT 0,
  release_notes  VARCHAR(500) NULL,
  active         TINYINT(1)   NOT NULL DEFAULT 1,
  created_at     TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at     TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  INDEX idx_app_releases_platform_active (platform, active),
  INDEX idx_app_releases_platform_code (platform, version_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Baseline matches admin-web/android/app/build.gradle (versionCode 3 / 1.1.1-prod)
INSERT INTO app_releases (
  platform, version_code, version_name, apk_path, force_update, release_notes, active
) VALUES (
  'android', 3, '1.1.1-prod', NULL, 0, 'Baseline installed build', 1
);
