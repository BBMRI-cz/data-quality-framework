package eu.bbmri_eric.quality.agent.dataquality.privacy;

import java.time.LocalDateTime;

/**
 * The noise state of a count as read from the append-only noise ledger: the value published most
 * recently, the epsilon used for it, and when it was drawn. It is the newest ledger entry for the
 * release key. The raw value the draw was anchored on stays recorded in the ledger but is never
 * part of this state — refresh decisions must not depend on data (#866).
 */
public record PreviousRelease(double published, Double epsilon, LocalDateTime drawnAt) {}
