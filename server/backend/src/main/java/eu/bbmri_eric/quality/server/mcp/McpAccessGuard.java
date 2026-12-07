package eu.bbmri_eric.quality.server.mcp;

import eu.bbmri_eric.quality.server.user.UserRole;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Enforces the admin role for MCP write tools. */
@Component
@ConditionalOnProperty(name = "app.mcp.enabled", havingValue = "true")
class McpAccessGuard {

  /** Fails unless the current authentication carries the admin role. */
  void requireAdmin() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    boolean isAdmin =
        authentication != null
            && authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(UserRole.ADMIN.getAuthority()::equals);
    if (!isAdmin) {
      throw new AccessDeniedException("Admin role required");
    }
  }
}
