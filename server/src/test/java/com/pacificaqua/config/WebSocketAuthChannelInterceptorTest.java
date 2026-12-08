package com.pacificaqua.config;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pacificaqua.auth.CustomUserDetailsService;
import com.pacificaqua.auth.JwtService;
import com.pacificaqua.auth.UserPrincipal;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.support.TestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WebSocketAuthChannelInterceptorTest {

  @Mock CustomUserDetailsService users;
  JwtService jwtService;
  WebSocketAuthChannelInterceptor interceptor;

  @BeforeEach
  void setUp() {
    jwtService = new JwtService(TestFixtures.appProperties());
    interceptor = new WebSocketAuthChannelInterceptor(jwtService, users);
  }

  @Test
  void connectWithBearerTokenSetsPrincipal() {
    var user = TestFixtures.user(7L, UserRole.HELPER);
    UserPrincipal principal = TestFixtures.principal(user);
    String token = jwtService.createAccessToken(user);
    when(users.loadById(7L)).thenReturn(principal);

    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
    accessor.setLeaveMutable(true);
    accessor.setNativeHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    Message<?> in = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

    Message<?> out = interceptor.preSend(in, mock(MessageChannel.class));
    StompHeaderAccessor outAcc = StompHeaderAccessor.wrap(out);
    assertNotNull(outAcc.getUser());
  }

  @Test
  void subscribeOwnHelperOrdersAllowed() {
    var user = TestFixtures.user(3L, UserRole.HELPER);
    UserPrincipal principal = TestFixtures.principal(user);
    var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
    accessor.setLeaveMutable(true);
    accessor.setDestination("/topic/helpers/3/orders");
    accessor.setUser(auth);
    Message<?> in = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

    interceptor.preSend(in, mock(MessageChannel.class));
  }

  @Test
  void subscribeAnotherHelperOrdersDenied() {
    var user = TestFixtures.user(3L, UserRole.HELPER);
    UserPrincipal principal = TestFixtures.principal(user);
    var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

    StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
    accessor.setLeaveMutable(true);
    accessor.setDestination("/topic/helpers/99/orders");
    accessor.setUser(auth);
    Message<?> in = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

    assertThrows(
        AccessDeniedException.class, () -> interceptor.preSend(in, mock(MessageChannel.class)));
  }
}