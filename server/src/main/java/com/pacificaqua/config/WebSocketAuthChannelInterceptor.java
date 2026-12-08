package com.pacificaqua.config;

import com.pacificaqua.auth.AuthCookieService;
import com.pacificaqua.auth.CustomUserDetailsService;
import com.pacificaqua.auth.JwtService;
import com.pacificaqua.auth.UserPrincipal;
import com.pacificaqua.domain.enums.UserRole;
import io.jsonwebtoken.Claims;
import java.security.Principal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Authenticates STOMP CONNECT with JWT (Authorization header or access cookie)
 * and authorizes helper order topic subscriptions.
 */
@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {
  private static final Pattern HELPER_ORDERS =
      Pattern.compile("^/topic/helpers/(\\d+)/orders$");

  private final JwtService jwtService;
  private final CustomUserDetailsService users;

  public WebSocketAuthChannelInterceptor(JwtService jwtService, CustomUserDetailsService users) {
    this.jwtService = jwtService;
    this.users = users;
  }

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor =
        MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor == null) return message;

    if (StompCommand.CONNECT.equals(accessor.getCommand())) {
      UserPrincipal principal = authenticate(accessor);
      var auth =
          new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
      accessor.setUser(auth);
      return message;
    }

    if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
      authorizeSubscribe(accessor);
    }
    return message;
  }

  private UserPrincipal authenticate(StompHeaderAccessor accessor) {
    String token = bearerFrom(accessor);
    if (token == null || token.isBlank()) {
      token = cookieFrom(accessor, AuthCookieService.ACCESS_COOKIE);
    }
    if (token == null || token.isBlank()) {
      throw new AccessDeniedException("WebSocket login required");
    }
    try {
      Claims claims = jwtService.parse(token);
      if (!jwtService.isAccess(claims)) {
        throw new AccessDeniedException("Invalid access token");
      }
      return (UserPrincipal) users.loadById(jwtService.userId(claims));
    } catch (AccessDeniedException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new AccessDeniedException("Invalid WebSocket token");
    }
  }

  private void authorizeSubscribe(StompHeaderAccessor accessor) {
    Principal user = accessor.getUser();
    if (!(user instanceof UsernamePasswordAuthenticationToken auth)
        || !(auth.getPrincipal() instanceof UserPrincipal principal)) {
      throw new AccessDeniedException("WebSocket login required");
    }
    String dest = accessor.getDestination();
    if (dest == null || dest.isBlank()) {
      throw new AccessDeniedException("Missing destination");
    }
    Matcher m = HELPER_ORDERS.matcher(dest);
    if (!m.matches()) {
      throw new AccessDeniedException("Subscription not allowed");
    }
    long helperId = Long.parseLong(m.group(1));
    UserRole role = principal.getRole();
    boolean office = role == UserRole.SUPERADMIN || role == UserRole.ADMIN || role == UserRole.ACCOUNTANT;
    if (office) return;
    if (principal.getId() != null && principal.getId() == helperId) return;
    throw new AccessDeniedException("Cannot subscribe to another helper's orders");
  }

  private static String bearerFrom(StompHeaderAccessor accessor) {
    String header = firstHeader(accessor, HttpHeaders.AUTHORIZATION);
    if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
      return header.substring(7).trim();
    }
    return null;
  }

  private String cookieFrom(StompHeaderAccessor accessor, String name) {
    String raw = firstHeader(accessor, HttpHeaders.COOKIE);
    if (raw == null || raw.isBlank()) {
      Object handshake = accessor.getSessionAttributes() == null
          ? null
          : accessor.getSessionAttributes().get("paAccessCookie");
      if (handshake instanceof String s && !s.isBlank()) return s;
      return null;
    }
    for (String part : raw.split(";")) {
      String p = part.trim();
      int eq = p.indexOf('=');
      if (eq <= 0) continue;
      if (name.equals(p.substring(0, eq).trim())) {
        String v = p.substring(eq + 1).trim();
        return v.isEmpty() ? null : v;
      }
    }
    return null;
  }

  private static String firstHeader(StompHeaderAccessor accessor, String name) {
    List<String> values = accessor.getNativeHeader(name);
    if (values == null || values.isEmpty()) return null;
    return values.get(0);
  }
}
