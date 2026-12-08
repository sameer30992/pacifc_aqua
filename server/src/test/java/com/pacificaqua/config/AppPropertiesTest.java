package com.pacificaqua.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AppPropertiesTest {

  @Test
  void nestedPropertiesRoundTrip() {
    AppProperties props = new AppProperties();
    assertSame(props.getJwt(), props.getJwt());
    props.getJwt().setSecret("secret");
    props.getJwt().setAccessTokenMinutes(30);
    props.getJwt().setRefreshTokenDays(7);
    assertEquals("secret", props.getJwt().getSecret());
    assertEquals(30, props.getJwt().getAccessTokenMinutes());
    assertEquals(7, props.getJwt().getRefreshTokenDays());

    props.getCors().setAllowedOrigins("http://a,http://b");
    assertEquals("http://a,http://b", props.getCors().getAllowedOrigins());

    props.getCookie().setSecure(true);
    props.getCookie().setSameSite("None");
    assertTrue(props.getCookie().isSecure());
    assertEquals("None", props.getCookie().getSameSite());

    props.getUpload().setDir("/tmp/up");
    assertEquals("/tmp/up", props.getUpload().getDir());

    props.getFcm().setEnabled(true);
    props.getFcm().setCredentialsPath("/keys.json");
    props.getFcm().setCredentialsJson("{}");
    assertTrue(props.getFcm().isEnabled());
    assertEquals("/keys.json", props.getFcm().getCredentialsPath());
    assertEquals("{}", props.getFcm().getCredentialsJson());
  }

  @Test
  void defaultsForFreshInstance() {
    AppProperties props = new AppProperties();
    assertEquals(60, props.getJwt().getAccessTokenMinutes());
    assertEquals(14, props.getJwt().getRefreshTokenDays());
    assertEquals("http://localhost:5173", props.getCors().getAllowedOrigins());
    assertFalse(props.getCookie().isSecure());
    assertFalse(props.getFcm().isEnabled());
  }
}