package eu.bbmri_eric.quality.server.mcp;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.bbmri_eric.quality.server.user.UserRole;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class McpAccessGuardTest {

  private final McpAccessGuard guard = new McpAccessGuard();

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void requireAdmin_withAdminRole_passes() {
    authenticate(UserRole.ADMIN);
    assertThatCode(() -> guard.requireAdmin()).doesNotThrowAnyException();
  }

  @Test
  void requireAdmin_withHumanUserRole_throws() {
    authenticate(UserRole.HUMAN_USER);
    assertThatThrownBy(() -> guard.requireAdmin()).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void requireAdmin_withoutAuthentication_throws() {
    SecurityContextHolder.clearContext();
    assertThatThrownBy(() -> guard.requireAdmin()).isInstanceOf(AccessDeniedException.class);
  }

  private void authenticate(UserRole role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "user", "n/a", List.of(new SimpleGrantedAuthority(role.getAuthority()))));
  }
}
