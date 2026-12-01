package eu.bbmri_eric.quality.agent.dataquality;

import eu.bbmri_eric.quality.agent.settings.DatabaseType;

/** Represents the type of quality check implementation. */
public enum QualityCheckType {
  /** Clinical Quality Language based check with a CQL query. */
  CQL,

  /** Java-based built-in check implementation. */
  JAVA,
  SQL,

  /** Python script based check. */
  PYTHON;

  /**
   * Tells whether checks of this type can execute against a data store of the given type. Mirrors
   * the store compatibility applied by the report pipeline when compiling the checks to run.
   *
   * @param databaseType the data store type configured for the agent
   * @return true if checks of this type run on the given data store type
   */
  public boolean runsOn(DatabaseType databaseType) {
    return switch (databaseType) {
      case FHIR -> this == CQL || this == JAVA;
      case SQL -> this == SQL;
      case OMICSBOX -> this == PYTHON;
    };
  }
}
