package eu.bbmri_eric.quality.agent.common.event;

import lombok.Getter;

/**
 * Event published after a reviewed manifest version has been installed on the agent, so other
 * modules (e.g. auditing) can react without the server module depending on them.
 */
@Getter
public class ManifestInstalledEvent {
  private final String serverName;
  private final String manifestName;
  private final Long manifestRemoteId;
  private final int version;
  private final int checkCount;
  private final String fingerprint;

  public ManifestInstalledEvent(
      String serverName,
      String manifestName,
      Long manifestRemoteId,
      int version,
      int checkCount,
      String fingerprint) {
    this.serverName = serverName;
    this.manifestName = manifestName;
    this.manifestRemoteId = manifestRemoteId;
    this.version = version;
    this.checkCount = checkCount;
    this.fingerprint = fingerprint;
  }
}
