package com.pacificaqua.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
  private final AppProperties props;
  private final WebSocketAuthChannelInterceptor authInterceptor;
  private final WebSocketAuthHandshakeInterceptor handshakeInterceptor;

  public WebSocketConfig(
      AppProperties props,
      WebSocketAuthChannelInterceptor authInterceptor,
      WebSocketAuthHandshakeInterceptor handshakeInterceptor) {
    this.props = props;
    this.authInterceptor = authInterceptor;
    this.handshakeInterceptor = handshakeInterceptor;
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    registry.enableSimpleBroker("/topic");
    registry.setApplicationDestinationPrefixes("/app");
  }

  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    List<String> origins = Arrays.stream(props.getCors().getAllowedOrigins().split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .toList();
    String[] patterns = origins.isEmpty()
        ? new String[] {"http://localhost:5173"}
        : origins.toArray(String[]::new);
    registry.addEndpoint("/ws")
        .addInterceptors(handshakeInterceptor)
        .setAllowedOriginPatterns(patterns);
  }

  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(authInterceptor);
  }
}
