package eu.bbmri_eric.quality.agent.server;

/** Thrown when a manifest version no longer matches the fingerprint confirmed for installation. */
public class ManifestChangedException extends RuntimeException {

  public ManifestChangedException(int version) {
    super(
        "Manifest version %d changed on the server after you reviewed it. Review the changes again before installing."
            .formatted(version));
  }
}
