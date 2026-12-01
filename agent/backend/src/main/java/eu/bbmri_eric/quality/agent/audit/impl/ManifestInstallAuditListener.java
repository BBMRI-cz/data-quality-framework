package eu.bbmri_eric.quality.agent.audit.impl;

import eu.bbmri_eric.quality.agent.audit.AuditAction;
import eu.bbmri_eric.quality.agent.common.CurrentUser;
import eu.bbmri_eric.quality.agent.common.event.ManifestInstalledEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Records manifest installs, published by the {@code server} module after the admin approved a
 * reviewed manifest version.
 */
@Component
class ManifestInstallAuditListener {

  private static final int FINGERPRINT_PREFIX_LENGTH = 12;

  private final AuditRecorder auditRecorder;
  private final CurrentUser currentUser;

  ManifestInstallAuditListener(AuditRecorder auditRecorder, CurrentUser currentUser) {
    this.auditRecorder = auditRecorder;
    this.currentUser = currentUser;
  }

  @EventListener
  void onManifestInstalled(ManifestInstalledEvent event) {
    auditRecorder.record(
        AuditRecord.of(AuditAction.MANIFEST_INSTALLED)
            .actor(currentUser.getUsername().orElse(null), currentUser.getUserId().orElse(null))
            .module("server")
            .details(
                "Installed manifest '%s' (id %d) version %d from server '%s' with %d quality checks; reviewed fingerprint %s"
                    .formatted(
                        event.getManifestName(),
                        event.getManifestRemoteId(),
                        event.getVersion(),
                        event.getServerName(),
                        event.getCheckCount(),
                        fingerprintPrefix(event.getFingerprint())))
            .build());
  }

  private String fingerprintPrefix(String fingerprint) {
    if (fingerprint == null) {
      return "";
    }
    return fingerprint.substring(0, Math.min(fingerprint.length(), FINGERPRINT_PREFIX_LENGTH));
  }
}
