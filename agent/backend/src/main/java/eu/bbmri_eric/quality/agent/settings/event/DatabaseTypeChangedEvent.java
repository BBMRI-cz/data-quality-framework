package eu.bbmri_eric.quality.agent.settings.event;

import eu.bbmri_eric.quality.agent.settings.DatabaseType;
import lombok.Getter;

@Getter
public class DatabaseTypeChangedEvent {
  private final DatabaseType databaseType;

  public DatabaseTypeChangedEvent(DatabaseType databaseType) {
    this.databaseType = databaseType;
  }
}
