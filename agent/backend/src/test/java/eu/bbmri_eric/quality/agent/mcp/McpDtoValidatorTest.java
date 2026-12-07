package eu.bbmri_eric.quality.agent.mcp;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckCreateDTO;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class McpDtoValidatorTest {

  private static ValidatorFactory factory;
  private static McpDtoValidator validator;

  @BeforeAll
  static void setUpValidator() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = new McpDtoValidator(factory.getValidator());
  }

  @AfterAll
  static void closeValidator() {
    factory.close();
  }

  @Test
  void validate_null_accepts() {
    assertDoesNotThrow(() -> validator.validate(null));
  }

  @Test
  void validate_validObject_accepts() {
    QualityCheckCreateDTO check =
        new QualityCheckCreateDTO("Valid check", "Valid", "define x: true", 50, 80, 0.1);

    assertDoesNotThrow(() -> validator.validate(check));
  }

  @Test
  void validate_violatingObject_throwsConstraintViolation() {
    QualityCheckCreateDTO check =
        new QualityCheckCreateDTO(" ", "Invalid", "define x: true", 50, 80, 0.1);

    assertThrows(ConstraintViolationException.class, () -> validator.validate(check));
  }
}
