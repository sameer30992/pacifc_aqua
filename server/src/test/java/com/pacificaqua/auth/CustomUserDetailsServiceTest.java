package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.pacificaqua.domain.User;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.support.TestFixtures;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CustomUserDetailsServiceTest {

  @Mock UserRepository users;
  @InjectMocks CustomUserDetailsService service;

  @Test
  void loadByPhoneOrEmail() {
    User user = TestFixtures.user(2L, com.pacificaqua.domain.enums.UserRole.HELPER);
    when(users.findByPhone("9000000002")).thenReturn(Optional.of(user));
    when(users.findByEmailIgnoreCase("user2@test.local")).thenReturn(Optional.of(user));

    assertEquals(2L, ((UserPrincipal) service.loadUserByUsername("9000000002")).getId());
    assertEquals(2L, ((UserPrincipal) service.loadUserByUsername("user2@test.local")).getId());
  }

  @Test
  void loadByIdAndMissingUser() {
    User user = TestFixtures.user(9L, com.pacificaqua.domain.enums.UserRole.ADMIN);
    when(users.findById(9L)).thenReturn(Optional.of(user));
    when(users.findByPhone("missing")).thenReturn(Optional.empty());
    when(users.findByEmailIgnoreCase("missing")).thenReturn(Optional.empty());

    assertEquals(9L, ((UserPrincipal) service.loadById(9L)).getId());
    assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("missing"));
  }
}