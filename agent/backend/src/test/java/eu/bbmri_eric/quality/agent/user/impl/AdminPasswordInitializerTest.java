package eu.bbmri_eric.quality.agent.user.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.user.domain.User;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AdminPasswordInitializerTest {

  private static final String ADMIN_USERNAME = "admin";
  private static final String NEW_PASSWORD = "newAdminPassword";

  private final PasswordEncoder passwordEncoder = new Argon2PasswordEncoder(16, 32, 1, 19456, 2);

  @Mock private UserRepository userRepository;
  @Mock private ApplicationArguments args;

  private AdminPasswordInitializer initializer(String adminPassword) {
    return new AdminPasswordInitializer(userRepository, passwordEncoder, adminPassword);
  }

  @Test
  void run_shouldNotTouchUser_whenPasswordIsBlank() {
    initializer("").run(args);
    initializer("   ").run(args);
    verifyNoInteractions(userRepository);
  }

  @Test
  void run_shouldStoreNewPassword_whenStoredHashDiffers() {
    User admin = new User(ADMIN_USERNAME, passwordEncoder.encode("adminpass"));
    when(userRepository.findByUsername(ADMIN_USERNAME)).thenReturn(Optional.of(admin));

    initializer(NEW_PASSWORD).run(args);

    assertTrue(passwordEncoder.matches(NEW_PASSWORD, admin.getPassword()));
    verify(userRepository).save(admin);
  }

  @Test
  void run_shouldKeepStoredPassword_whenStoredHashAlreadyMatches() {
    String storedHash = passwordEncoder.encode(NEW_PASSWORD);
    User admin = new User(ADMIN_USERNAME, storedHash);
    when(userRepository.findByUsername(ADMIN_USERNAME)).thenReturn(Optional.of(admin));

    initializer(NEW_PASSWORD).run(args);

    assertEquals(storedHash, admin.getPassword());
    verify(userRepository, never()).save(any());
  }

  @Test
  void run_shouldStoreWeakPassword_whenPolicyNotMet() {
    User admin = new User(ADMIN_USERNAME, passwordEncoder.encode("adminpass"));
    when(userRepository.findByUsername(ADMIN_USERNAME)).thenReturn(Optional.of(admin));

    initializer("short").run(args);

    assertTrue(passwordEncoder.matches("short", admin.getPassword()));
    verify(userRepository).save(admin);
  }

  @Test
  void run_shouldNotStorePassword_whenAdminUserIsMissing() {
    when(userRepository.findByUsername(ADMIN_USERNAME)).thenReturn(Optional.empty());

    initializer(NEW_PASSWORD).run(args);

    verify(userRepository, never()).save(any());
  }
}
