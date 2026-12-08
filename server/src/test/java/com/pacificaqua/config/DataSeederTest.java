package com.pacificaqua.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.domain.User;
import com.pacificaqua.repo.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.boot.ApplicationArguments;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DataSeederTest {

  @Mock UserRepository users;
  @Mock PasswordEncoder encoder;
  @Mock ApplicationArguments args;
  @InjectMocks DataSeeder seeder;

  @Test
  void runSeedsWhenUsersMissing() {
    when(users.findByPhone("9999999999")).thenReturn(Optional.empty());
    when(users.findByEmailIgnoreCase("sameer@pacificaqua.local")).thenReturn(Optional.empty());
    when(users.findByPhone("9000000001")).thenReturn(Optional.empty());
    when(users.findByPhone("9000000002")).thenReturn(Optional.empty());
    when(users.findByPhone("9000000003")).thenReturn(Optional.empty());
    when(encoder.encode(any())).thenReturn("hashed");

    seeder.run(args);

    verify(users, times(4)).save(any(User.class));
    verify(encoder).encode("admin123");
    verify(encoder, times(3)).encode("helper123");
  }

  @Test
  void runSkipsExistingOwnerAndHelpers() {
    User existing = new User();
    when(users.findByPhone("9999999999")).thenReturn(Optional.of(existing));
    when(users.findByPhone("9000000001")).thenReturn(Optional.of(existing));
    when(users.findByPhone("9000000002")).thenReturn(Optional.of(existing));
    when(users.findByPhone("9000000003")).thenReturn(Optional.of(existing));

    seeder.run(args);

    verify(users, never()).save(any());
    verify(encoder, never()).encode(any());
  }

  @Test
  void runSwallowsIntegrityViolation() {
    when(users.findByPhone(any())).thenThrow(new DataIntegrityViolationException("dup"));
    seeder.run(args);
    verify(users, never()).save(any());
  }
}