package eu.bbmri_eric.quality.agent.dataquality.privacy;

/** One count to release under a ledger key, with its per-release epsilon and sensitivity. */
public record ReleaseRequest(ReleaseKey key, int count, double epsilon, int sensitivity) {}
