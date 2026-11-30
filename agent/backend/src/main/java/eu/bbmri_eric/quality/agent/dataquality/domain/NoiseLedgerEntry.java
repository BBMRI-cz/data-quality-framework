package eu.bbmri_eric.quality.agent.dataquality.domain;

import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * One append-only ledger entry: the noisy value the agent published for a release key — the SHA-256
 * of a check query or a fixed total name — together with the raw value that draw was anchored on.
 * Rows are never updated or deleted by feature code, so noise reuse survives report deletion, check
 * re-creation and manifest reinstalls.
 */
@Entity
@Table(name = "noise_ledger")
@Getter
@Setter
public class NoiseLedgerEntry {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotNull private String releaseKey;
  @NotNull private Integer rawValue;
  @NotNull private Double releasedValue;
  private Double epsilon;
  @NotNull private Integer sensitivity;

  @Enumerated(EnumType.STRING)
  private NoiseMechanism mechanism;

  @NotNull private LocalDateTime drawnAt;
  private Long reportId;

  protected NoiseLedgerEntry() {}
}
