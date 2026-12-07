package eu.bbmri_eric.quality.server.mcp;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Validates MCP tool input objects against their bean constraints. */
@Component
@ConditionalOnProperty(name = "app.mcp.enabled", havingValue = "true")
class McpDtoValidator {

  private final Validator validator;

  McpDtoValidator(Validator validator) {
    this.validator = validator;
  }

  /** Validates the given value and fails with all constraint violations. */
  void validate(Object value) {
    if (value == null) {
      throw new ConstraintViolationException("Required argument is missing", Set.of());
    }
    Set<ConstraintViolation<Object>> violations = validator.validate(value);
    if (!violations.isEmpty()) {
      throw new ConstraintViolationException(violations);
    }
  }
}
