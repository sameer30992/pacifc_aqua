package com.pacificaqua.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pacificaqua.support.TestFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.boot.ApplicationArguments;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProdSecurityValidatorTest {

  @Mock private ApplicationArguments args;

  @Test
  void skipsChecksInDevWithInsecureCookies() {
    AppProperties props = TestFixtures.appProperties();
    Environment env = new MockEnvironment();
    ProdSecurityValidator validator = new ProdSecurityValidator(props, env);
    assertDoesNotThrow(() -> validator.run(args));
  }

  @Test
  void prodProfileRequiresStrongSecret() {
    AppProperties props = TestFixtures.appProperties();
    props.getJwt().setSecret("pacific-aqua-dev-secret-change-me-32chars-min");
    MockEnvironment env = new MockEnvironment();
    env.setActiveProfiles("prod");
    ProdSecurityValidator validator = new ProdSecurityValidator(props, env);
    assertThrows(IllegalStateException.class, () -> validator.run(args));
  }

  @Test
  void secureCookieTriggersValidationEvenWithoutProd() {
    AppProperties props = TestFixtures.appProperties();
    props.getCookie().setSecure(true);
    props.getJwt().setSecret("short");
    MockEnvironment env = new MockEnvironment();
    ProdSecurityValidator validator = new ProdSecurityValidator(props, env);
    assertThrows(IllegalStateException.class, () -> validator.run(args));
  }

  @Test
  void prodPassesWithValidConfig() {
    AppProperties props = TestFixtures.appProperties();
    props.getJwt().setSecret("unique-production-secret-key-32bytes-ok!!");
    props.getCors().setAllowedOrigins("https://admin.example.com");
    props.getCookie().setSecure(true);
    MockEnvironment env = new MockEnvironment();
    env.setActiveProfiles("prod");
    ProdSecurityValidator validator = new ProdSecurityValidator(props, env);
    assertDoesNotThrow(() -> validator.run(args));
  }

  @Test
  void prodRejectsTrycloudflareOrigins() {
    AppProperties props = TestFixtures.appProperties();
    props.getJwt().setSecret("unique-production-secret-key-32bytes-ok!!");
    props.getCors().setAllowedOrigins("https://foo.trycloudflare.com");
    MockEnvironment env = new MockEnvironment();
    env.setActiveProfiles("prod");
    ProdSecurityValidator validator = new ProdSecurityValidator(props, env);
    assertThrows(IllegalStateException.class, () -> validator.run(args));
  }

  @Test
  void prodRejectsBlankJwt() {
    AppProperties props = TestFixtures.appProperties();
    props.getJwt().setSecret("  ");
    props.getCors().setAllowedOrigins("https://admin.example.com");
    MockEnvironment env = new MockEnvironment();
    env.setActiveProfiles("prod");
    ProdSecurityValidator validator = new ProdSecurityValidator(props, env);
    assertThrows(IllegalStateException.class, () -> validator.run(args));
  }
}