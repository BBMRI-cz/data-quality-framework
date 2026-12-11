package eu.bbmri_eric.quality.server.dataquality.domain;

import java.time.Instant;

/** Says which report was published, by whom and when. */
public record PublicationStamp(String reportId, String publishedBy, Instant publishedAt) {}
