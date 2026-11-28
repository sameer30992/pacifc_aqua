package com.pacificaqua.config;

import com.pacificaqua.auth.JwtAuthFilter;
import com.pacificaqua.security.AuthAbuseFilter;
import com.pacificaqua.security.MutatingRequestGuardFilter;
import com.pacificaqua.security.SecurityHeadersFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Prevent double-registration: filters run only inside Spring Security chain. */
@Configuration
public class FilterConfig {

  @Bean
  FilterRegistrationBean<JwtAuthFilter> jwtAuthRegistration(JwtAuthFilter filter) {
    return disabled(filter);
  }

  @Bean
  FilterRegistrationBean<AuthAbuseFilter> authAbuseRegistration(AuthAbuseFilter filter) {
    return disabled(filter);
  }

  @Bean
  FilterRegistrationBean<MutatingRequestGuardFilter> mutatingGuardRegistration(
      MutatingRequestGuardFilter filter) {
    return disabled(filter);
  }

  @Bean
  FilterRegistrationBean<SecurityHeadersFilter> securityHeadersRegistration(
      SecurityHeadersFilter filter) {
    return disabled(filter);
  }

  private static <T extends jakarta.servlet.Filter> FilterRegistrationBean<T> disabled(T filter) {
    FilterRegistrationBean<T> bean = new FilterRegistrationBean<>(filter);
    bean.setEnabled(false);
    return bean;
  }
}
