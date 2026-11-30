package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;

/** One count to release under a ledger key. */
record ReleaseRequest(ReleaseKey key, int count, double epsilon, int sensitivity) {}
