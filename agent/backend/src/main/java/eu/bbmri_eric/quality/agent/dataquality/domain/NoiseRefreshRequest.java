package eu.bbmri_eric.quality.agent.dataquality.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** A pending admin request for a fresh noise draw for one release key. */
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
