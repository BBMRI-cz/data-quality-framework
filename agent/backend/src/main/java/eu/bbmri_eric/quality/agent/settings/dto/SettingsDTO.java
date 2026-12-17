package eu.bbmri_eric.quality.agent.settings.dto;

import eu.bbmri_eric.quality.agent.settings.DatabaseType;
import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PACKAGE)
@Builder
@Schema(description = "Application settings Data Transfer Object")
public class SettingsDTO {

  @Schema(
      description = "Agent identifier",
      example = "agent-12345",
      accessMode = Schema.AccessMode.READ_ONLY)
  private String agentId;

  @Size(max = 500, message = "FHIR URL must not exceed 500 characters")
  @Pattern(regexp = "^$|^https?://.*", message = "FHIR URL must be a valid HTTP or HTTPS URL")
  @Schema(
      description = "FHIR server URL",
      example = "http://localhost:8080/fhir",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private String fhirUrl;

  @Size(max = 100, message = "FHIR username must not exceed 100 characters")
  @Schema(
      description = "FHIR server username",
      example = "admin",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private String fhirUsername;

  @Size(max = 100, message = "FHIR password must not exceed 100 characters")
  @Schema(
      description = "FHIR server password (Base64-encoded)",
      example = "cGFzc3dvcmQ=",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private String fhirPassword;

  @DecimalMin(value = "0.1", message = "Epsilon must be at least 0.1")
  @DecimalMax(value = "10", message = "Epsilon must not exceed 10")
  @Schema(description = "Privacy budget (ε)", example = "3.0")
  private Double epsilon;

  @Positive(message = "Delta must be positive")
  @DecimalMax(value = "0.00001", message = "Delta must not exceed 1e-5")
  @Schema(description = "Delta parameter (δ) - probability of privacy failure", example = "1e-8")
  private Double delta;

  @Min(value = 10, message = "Minimum threshold must be at least 10")
  @Schema(
      description = "Minimum threshold for low count suppression",
      example = "50",
      requiredMode = Schema.RequiredMode.REQUIRED)
  private Integer minThreshold;

  @Min(value = 1, message = "Noise refresh period must be at least 1 day")
  @Max(value = 3650, message = "Noise refresh period must not exceed 3650 days")
  @Schema(
      description =
          "Days after which a published value gets a scheduled fresh noise draw (default 90)",
      example = "90")
  private Integer noiseRefreshPeriodDays;

  @Schema(
      description =
          "Send reports to the registered central servers automatically, including the nightly report (default true)",
      example = "true")
  private Boolean automaticReporting;

  @Schema(description = "Noise mechanism (LAPLACE or GAUSSIAN)", example = "LAPLACE")
  private NoiseMechanism noiseMechanism;

  @Schema(description = "Database type (FHIR, SQL or OMICSBOX)", example = "FHIR")
  private DatabaseType databaseType;

  @Size(max = 500, message = "SQL URL must not exceed 500 characters")
  @Pattern(regexp = "^$|^jdbc:.*", message = "SQL URL must be a valid JDBC URL")
  @Schema(
      description = "SQL database JDBC URL",
      example = "jdbc:postgresql://localhost:5432/quality",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private String sqlUrl;

  @Size(max = 100, message = "SQL username must not exceed 100 characters")
  @Schema(
      description = "SQL database username",
      example = "dbuser",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private String sqlUsername;

  @Size(max = 100, message = "SQL password must not exceed 100 characters")
  @Schema(
      description = "SQL database password (Base64-encoded)",
      example = "cGFzc3dvcmQ=",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private String sqlPassword;

  @Size(max = 500, message = "OmicsBox URL must not exceed 500 characters")
  @Pattern(regexp = "^$|^https?://.*", message = "OmicsBox URL must be a valid HTTP or HTTPS URL")
  @Schema(
      description = "OmicsBox sandbox URL",
      example = "http://localhost:8080",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private String omicsboxUrl;

  @Size(max = 500, message = "OmicsBox API token must not exceed 500 characters")
  @Schema(
      description = "OmicsBox sandbox API token (sent as Bearer token)",
      example = "changeme",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private String omicsboxApiToken;
}
