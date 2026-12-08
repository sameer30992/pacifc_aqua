package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.support.TestFixtures;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthCookieServiceTest {

  @Mock HttpServletRequest request;
  @Mock HttpServletResponse response;

  @Test
  void writeClearAndReadCookies() {
    AuthCookieService cookies = new AuthCookieService(TestFixtures.appProperties());
    cookies.writeTokens(response, "access-value", "refresh-value");
    verify(response, times(2)).addHeader(eq("Set-Cookie"), anyString());

    cookies.clear(response);
    verify(response, times(4)).addHeader(eq("Set-Cookie"), anyString());

    when(request.getCookies())
        .thenReturn(
            new Cookie[] {
              new Cookie(AuthCookieService.ACCESS_COOKIE, "a"),
              new Cookie(AuthCookieService.REFRESH_COOKIE, "")
            });
    assertEquals("a", cookies.read(request, AuthCookieService.ACCESS_COOKIE));
    assertNull(cookies.read(request, AuthCookieService.REFRESH_COOKIE));
    assertNull(cookies.read(request, "missing"));
  }
}