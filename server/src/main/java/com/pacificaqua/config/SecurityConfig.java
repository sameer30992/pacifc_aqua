package com.pacificaqua.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacificaqua.auth.JwtAuthFilter;
import com.pacificaqua.common.ApiError;
import com.pacificaqua.security.AuthAbuseFilter;
import com.pacificaqua.security.MutatingRequestGuardFilter;
import com.pacificaqua.security.SecurityHeadersFilter;
import java.util.Arrays;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
    return config.getAuthenticationManager();
  }

  @Bean
  SecurityFilterChain filterChain(
      HttpSecurity http,
      JwtAuthFilter jwtAuthFilter,
      AuthAbuseFilter authAbuseFilter,
      MutatingRequestGuardFilter mutatingRequestGuardFilter,
      SecurityHeadersFilter securityHeadersFilter,
      ObjectMapper mapper) throws Exception {
    http.csrf(csrf -> csrf.disable())
        .cors(Customizer.withDefaults())
        .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .exceptionHandling(ex -> ex
            .authenticationEntryPoint((req, res, e) -> {
              res.setStatus(401);
              res.setContentType(MediaType.APPLICATION_JSON_VALUE);
              mapper.writeValue(res.getOutputStream(), ApiError.of("UNAUTHORIZED", "Login required"));
            })
            .accessDeniedHandler((req, res, e) -> {
              res.setStatus(403);
              res.setContentType(MediaType.APPLICATION_JSON_VALUE);
              mapper.writeValue(res.getOutputStream(), ApiError.of("FORBIDDEN", "Access denied"));
            }))
        .authorizeHttpRequests(auth -> auth
            // /auth/signup remains reachable only to return a hard disable response (no account creation).
            .requestMatchers("/auth/login", "/auth/signup", "/auth/refresh").permitAll()
            // Handshake is public; STOMP CONNECT/SUBSCRIBE require JWT (WebSocketAuthChannelInterceptor).
            .requestMatchers("/ws", "/ws/**").permitAll()
            .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
            .requestMatchers("/uploads/**").permitAll()
            .requestMatchers("/app/updates/**").permitAll()
            .requestMatchers("/assets/**", "/", "/index.html", "/favicon.ico", "/favicon.svg").permitAll()
            .anyRequest().authenticated())
        .headers(headers -> headers
            .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000))
            .contentTypeOptions(Customizer.withDefaults())
            .frameOptions(frame -> frame.deny()))
        .addFilterBefore(securityHeadersFilter, UsernamePasswordAuthenticationFilter.class)
        .addFilterBefore(authAbuseFilter, UsernamePasswordAuthenticationFilter.class)
        .addFilterBefore(mutatingRequestGuardFilter, UsernamePasswordAuthenticationFilter.class)
        .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
    return http.build();
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(AppProperties props) {
    CorsConfiguration config = new CorsConfiguration();
    List<String> origins = Arrays.stream(props.getCors().getAllowedOrigins().split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .toList();
    config.setAllowedOriginPatterns(origins);
    config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("*"));
    config.setAllowCredentials(true);
    config.setMaxAge(3600L);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return source;
  }
}
