package eu.bbmri_eric.quality.agent.server.dto;

/** Identifies one version of a manifest published by a registered central server. */
public record ManifestVersionRef(String serverId, Long manifestId, int version) {}
