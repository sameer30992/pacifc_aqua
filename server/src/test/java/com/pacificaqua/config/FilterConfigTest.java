package com.pacificaqua.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

import com.pacificaqua.auth.JwtAuthFilter;
import com.pacificaqua.security.AuthAbuseFilter;
import com.pacificaqua.security.MutatingRequestGuardFilter;
import com.pacificaqua.security.SecurityHeadersFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

class FilterConfigTest {

  private final FilterConfig config = new FilterConfig();

  @Test
  void securityFiltersRegisteredButDisabled() {
    JwtAuthFilter jwt = mock(JwtAuthFilter.class);
    AuthAbuseFilter abuse = mock(AuthAbuseFilter.class);
    MutatingRequestGuardFilter guard = mock(MutatingRequestGuardFilter.class);
    SecurityHeadersFilter headers = mock(SecurityHeadersFilter.class);

    FilterRegistrationBean<JwtAuthFilter> jwtBean = config.jwtAuthRegistration(jwt);
    FilterRegistrationBean<AuthAbuseFilter> abuseBean = config.authAbuseRegistration(abuse);
    FilterRegistrationBean<MutatingRequestGuardFilter> guardBean =
        config.mutatingGuardRegistration(guard);
    FilterRegistrationBean<SecurityHeadersFilter> headersBean =
        config.securityHeadersRegistration(headers);

    assertSame(jwt, jwtBean.getFilter());
    assertSame(abuse, abuseBean.getFilter());
    assertSame(guard, guardBean.getFilter());
    assertSame(headers, headersBean.getFilter());
    assertFalse(jwtBean.isEnabled());
    assertFalse(abuseBean.isEnabled());
    assertFalse(guardBean.isEnabled());
    assertFalse(headersBean.isEnabled());
  }
}