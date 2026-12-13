package com.pacificaqua.auth;

import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import io.jsonwebtoken.Claims;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class UserPrincipal implements UserDetails {
  private final Long id;
  private final String name;
  private final String phone;
  private final String email;
  private final String avatarPath;
  private final String passwordHash;
  private final UserRole role;
  private final UserStatus status;

  public UserPrincipal(User user) {
    this.id = user.getId();
    this.name = user.getName();
    this.phone = user.getPhone();
    this.email = user.getEmail();
    this.avatarPath = user.getAvatarPath();
    this.passwordHash = user.getPasswordHash();
    this.role = user.getRole();
    this.status = user.getStatus();
  }

  /** Build from access-token claims — avoids a DB round-trip on every request. */
  public static UserPrincipal fromAccessClaims(Claims claims) {
    Long id = Long.valueOf(claims.getSubject());
    String name = claims.get("name", String.class);
    String phone = claims.get("phone", String.class);
    String email = claims.get("email", String.class);
    String avatarPath = claims.get("avatarPath", String.class);
    UserRole role = UserRole.valueOf(claims.get("role", String.class));
    String statusRaw = claims.get("status", String.class);
    UserStatus status =
        statusRaw == null || statusRaw.isBlank() ? UserStatus.ACTIVE : UserStatus.valueOf(statusRaw);
    return new UserPrincipal(id, name, phone, email, avatarPath, "", role, status);
  }

  private UserPrincipal(
      Long id,
      String name,
      String phone,
      String email,
      String avatarPath,
      String passwordHash,
      UserRole role,
      UserStatus status) {
    this.id = id;
    this.name = name;
    this.phone = phone;
    this.email = email;
    this.avatarPath = avatarPath;
    this.passwordHash = passwordHash;
    this.role = role;
    this.status = status;
  }

  public Long getId() { return id; }
  public String getName() { return name; }
  public String getPhone() { return phone; }
  public String getEmail() { return email; }
  public String getAvatarPath() { return avatarPath; }
  public UserRole getRole() { return role; }
  public UserStatus getStatus() { return status; }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
  }

  @Override
  public String getPassword() { return passwordHash; }

  @Override
  public String getUsername() { return phone; }

  @Override
  public boolean isAccountNonExpired() { return true; }

  @Override
  public boolean isAccountNonLocked() { return status == UserStatus.ACTIVE; }

  @Override
  public boolean isCredentialsNonExpired() { return true; }

  @Override
  public boolean isEnabled() { return status == UserStatus.ACTIVE; }
}
