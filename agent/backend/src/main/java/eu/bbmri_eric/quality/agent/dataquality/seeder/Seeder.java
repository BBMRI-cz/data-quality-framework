package eu.bbmri_eric.quality.agent.dataquality.seeder;

/**
 * One-time, idempotent initialisation of derived data, executed once at application startup by
 * {@link SeederRunner}. Running {@code seed()} again must never change anything that is already in
 * place.
 */
public interface Seeder {

  /** Performs the initialisation; must be a no-op once the data is in place. */
  void seed();
}
