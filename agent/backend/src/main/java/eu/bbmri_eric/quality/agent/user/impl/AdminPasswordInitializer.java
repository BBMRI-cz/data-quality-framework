package eu.bbmri_eric.quality.agent.user.impl;

import eu.bbmri_eric.quality.agent.user.domain.User;
import eu.bbmri_eric.quality.agent.user.dto.PasswordChangeRequest;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets the admin password from {@code app.admin.password} on startup, before the web server accepts
 * requests.
 */
@Component
class AdminPasswordInitializer implements SmartInitializingSingleton {

  private static final Logger log = LoggerFactory.getLogger(AdminPasswordInitializer.class);
  private static final String ADMIN_USERNAME = "admin";
  private static final Pattern PASSWORD_PATTERN =
      Pattern.compile(PasswordChangeRequest.PASSWORD_PATTERN);

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final String adminPassword;

  AdminPasswordInitializer(
      UserRepository userRepository, PasswordEncoder passwordEncoder, Environment environment) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.adminPassword = environment.getProperty("app.admin.password", "");
  }

  @Override
  @Transactional
  public void afterSingletonsInstantiated() {
    if (adminPassword == null || adminPassword.isBlank()) {
      return;
    }
    warnIfWeak();
    Optional<User> admin = userRepository.findByUsername(ADMIN_USERNAME);
    if (admin.isEmpty()) {
      log.warn("Admin user not found; APP_ADMIN_PASSWORD ignored");
      return;
    }
    storePassword(admin.get());
  }

  private void warnIfWeak() {
    // The UI password policy is intentionally not enforced here; a weak value is only warned about.
    if (!PASSWORD_PATTERN.matcher(adminPassword).matches()) {
      log.warn(
          "APP_ADMIN_PASSWORD does not meet the password policy (at least 8 letters, digits or"
              + " special characters); applying it anyway");
    }
  }

  private void storePassword(User admin) {
    if (passwordEncoder.matches(adminPassword, admin.getPassword())) {
      return;
    }
    admin.setPassword(passwordEncoder.encode(adminPassword));
    userRepository.save(admin);
    log.info("Admin password set from APP_ADMIN_PASSWORD");
  }
}
