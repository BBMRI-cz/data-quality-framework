package eu.bbmri_eric.quality.agent.dataquality.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * A pending admin request for a fresh noise draw for one release key (#866). One row per key,
 * overwritten on repeated requests; the mere presence of the row makes the next draw fresh and any
 * fresh draw consumes it, so a request carries no count information and its timestamp serves for
 * audit only.
 */
@Entity
@Table(name = "noise_refresh_request")
@Getter
@Setter
public class NoiseRefreshRequest {

  @Id private String releaseKey;

  @NotNull private LocalDateTime requestedAt;

  public NoiseRefreshRequest(String releaseKey) {
    this.releaseKey = releaseKey;
  }

  protected NoiseRefreshRequest() {}
}
