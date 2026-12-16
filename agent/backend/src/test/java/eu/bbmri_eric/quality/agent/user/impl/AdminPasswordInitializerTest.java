package eu.bbmri_eric.quality.agent.user.impl;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AdminPasswordInitializerTest {

  private static final String ADMIN_USERNAME = "admin";
  private static final String NEW_PASSWORD = "newAdminPassword";

  private final PasswordEncoder passwordEncoder = new Argon2PasswordEncoder(16, 32, 1, 19456, 2);

  @Mock private UserRepository userRepository;

  private AdminPasswordInitializer initializer(String adminPassword) {
    return new AdminPasswordInitializer(
        userRepository,
        passwordEncoder,
        new MockEnvironment().withProperty("app.admin.password", adminPassword));
  }

  @Test
  void afterSingletonsInstantiated_shouldNotTouchUser_whenPasswordIsBlank() {
    initializer("").afterSingletonsInstantiated();
    initializer("   ").afterSingletonsInstantiated();
    verifyNoInteractions(userRepository);
  }

  @Test
  void afterSingletonsInstantiated_shouldStoreNewPassword_whenStoredHashDiffers() {
    User admin = new User(ADMIN_USERNAME, passwordEncoder.encode("adminpass"));
    when(userRepository.findByUsername(ADMIN_USERNAME)).thenReturn(Optional.of(admin));

    initializer(NEW_PASSWORD).afterSingletonsInstantiated();

    assertTrue(passwordEncoder.matches(NEW_PASSWORD, admin.getPassword()));
    verify(userRepository).save(admin);
  }

  @Test
  void afterSingletonsInstantiated_shouldKeepStoredPassword_whenStoredHashAlreadyMatches() {
    String storedHash = passwordEncoder.encode(NEW_PASSWORD);
    User admin = new User(ADMIN_USERNAME, storedHash);
    when(userRepository.findByUsername(ADMIN_USERNAME)).thenReturn(Optional.of(admin));

    initializer(NEW_PASSWORD).afterSingletonsInstantiated();

    assertEquals(storedHash, admin.getPassword());
    verify(userRepository, never()).save(any());
  }

  @Test
  void afterSingletonsInstantiated_shouldStoreWeakPassword_whenPolicyNotMet() {
    User admin = new User(ADMIN_USERNAME, passwordEncoder.encode("adminpass"));
    when(userRepository.findByUsername(ADMIN_USERNAME)).thenReturn(Optional.of(admin));

    initializer("short").afterSingletonsInstantiated();

    assertTrue(passwordEncoder.matches("short", admin.getPassword()));
    verify(userRepository).save(admin);
  }

  @Test
  void afterSingletonsInstantiated_shouldNotStorePassword_whenAdminUserIsMissing() {
    when(userRepository.findByUsername(ADMIN_USERNAME)).thenReturn(Optional.empty());

    initializer(NEW_PASSWORD).afterSingletonsInstantiated();

    verify(userRepository, never()).save(any());
  }

  @Test
  void contextStartup_shouldStorePasswordLiterally_whenValueLooksLikeSpel() {
    User admin = new User(ADMIN_USERNAME, passwordEncoder.encode("adminpass"));
    when(userRepository.findByUsername(ADMIN_USERNAME)).thenReturn(Optional.of(admin));

    new ApplicationContextRunner()
        .withPropertyValues("app.admin.password=Admin#{2*2}Secret")
        .withBean(UserRepository.class, () -> userRepository)
        .withBean(PasswordEncoder.class, () -> passwordEncoder)
        .withUserConfiguration(AdminPasswordInitializer.class)
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              assertTrue(passwordEncoder.matches("Admin#{2*2}Secret", admin.getPassword()));
              verify(userRepository).save(admin);
            });
  }
}
