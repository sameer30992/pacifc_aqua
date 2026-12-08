package com.pacificaqua.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Fail closed in production when JWT/CORS secrets are missing or still set to known defaults.
 */
@Component
@Order(0)
public class ProdSecurityValidator implements ApplicationRunner {
  private static final Logger log = LoggerFactory.getLogger(ProdSecurityValidator.class);
  private static final String DEV_JWT_SECRET = "pacific-aqua-dev-secret-change-me-32chars-min";

  private final AppProperties props;
  private final Environment env;

  public ProdSecurityValidator(AppProperties props, Environment env) {
    this.props = props;
    this.env = env;
  }

  @Override
  public void run(ApplicationArguments args) {
    boolean prodProfile = false;
    for (String p : env.getActiveProfiles()) {
      if ("prod".equalsIgnoreCase(p)) {
        prodProfile = true;
        break;
      }
    }
    boolean cookieSecure = props.getCookie().isSecure();
    if (!prodProfile && !cookieSecure) {
      return;
    }

    String secret = props.getJwt().getSecret();
    if (secret == null || secret.isBlank()) {
      fail("APP_JWT_SECRET is required in production");
    }
    if (secret.equals(DEV_JWT_SECRET) || secret.startsWith("change-me")) {
      fail("APP_JWT_SECRET must be a unique random value (not the default/placeholder)");
    }
    if (secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
      fail("APP_JWT_SECRET must be at least 32 bytes");
    }

    String origins = props.getCors().getAllowedOrigins();
    if (origins == null || origins.isBlank()) {
      fail("APP_CORS_ORIGINS is required in production");
    }
    if (origins.contains("trycloudflare.com")) {
      fail("APP_CORS_ORIGINS must not include trycloudflare wildcards in production");
    }

    log.info("Production security checks passed (JWT secret + CORS)");
  }

  private static void fail(String message) {
    throw new IllegalStateException("Refusing to start: " + message);
  }
}
