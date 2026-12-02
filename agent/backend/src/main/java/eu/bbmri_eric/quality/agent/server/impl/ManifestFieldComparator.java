package eu.bbmri_eric.quality.agent.server.impl;

import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.server.dto.ManifestFieldChangeDto;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/** Reports the settings of an installed check that differ from the published one. */
@Component
class ManifestFieldComparator {

  List<ManifestFieldChangeDto> compare(QualityCheckDTO installed, QualityCheckDTO published) {
    List<ManifestFieldChangeDto> changes = new ArrayList<>();
    addIfDifferent(changes, "type", installed.getType(), published.getType());
    addIfDifferent(changes, "description", installed.getDescription(), published.getDescription());
    addIfDifferent(
        changes,
        "warningThreshold",
        installed.getWarningThreshold(),
        published.getWarningThreshold());
    addIfDifferent(
        changes, "errorThreshold", installed.getErrorThreshold(), published.getErrorThreshold());
    addIfDifferent(
        changes, "epsilonBudget", installed.getEpsilonBudget(), published.getEpsilonBudget());
    return List.copyOf(changes);
  }

  private void addIfDifferent(
      List<ManifestFieldChangeDto> changes, String field, Object installed, Object published) {
    if (isSameValue(installed, published)) {
      return;
    }
    ManifestFieldChangeDto change = new ManifestFieldChangeDto();
    change.setField(field);
    change.setInstalled(textOf(installed));
    change.setPublished(textOf(published));
    changes.add(change);
  }

  private boolean isSameValue(Object installed, Object published) {
    if (installed instanceof Double installedNumber
        && published instanceof Double publishedNumber) {
      return Double.compare(installedNumber, publishedNumber) == 0;
    }
    return Objects.equals(installed, published);
  }

  private String textOf(Object value) {
    return value == null ? null : String.valueOf(value);
  }
}
