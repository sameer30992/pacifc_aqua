package com.pacificaqua.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {
  private final Jwt jwt = new Jwt();
  private final Cors cors = new Cors();
  private final Cookie cookie = new Cookie();
  private final Upload upload = new Upload();

  public Jwt getJwt() { return jwt; }
  public Cors getCors() { return cors; }
  public Cookie getCookie() { return cookie; }
  public Upload getUpload() { return upload; }

  public static class Jwt {
    private String secret;
    private long accessTokenMinutes = 480;
    private long refreshTokenDays = 30;

    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }
    public long getAccessTokenMinutes() { return accessTokenMinutes; }
    public void setAccessTokenMinutes(long accessTokenMinutes) { this.accessTokenMinutes = accessTokenMinutes; }
    public long getRefreshTokenDays() { return refreshTokenDays; }
    public void setRefreshTokenDays(long refreshTokenDays) { this.refreshTokenDays = refreshTokenDays; }
  }

  public static class Cors {
    private String allowedOrigins = "http://localhost:5173";

    public String getAllowedOrigins() { return allowedOrigins; }
    public void setAllowedOrigins(String allowedOrigins) { this.allowedOrigins = allowedOrigins; }
  }

  public static class Cookie {
    /** Set true behind HTTPS (production). */
    private boolean secure = false;
    private String sameSite = "Lax";

    public boolean isSecure() { return secure; }
    public void setSecure(boolean secure) { this.secure = secure; }
    public String getSameSite() { return sameSite; }
    public void setSameSite(String sameSite) { this.sameSite = sameSite; }
  }

  public static class Upload {
    /** Local directory for saved avatars (served at /uploads/**). */
    private String dir = "./data/uploads";

    public String getDir() { return dir; }
    public void setDir(String dir) { this.dir = dir; }
  }
}
