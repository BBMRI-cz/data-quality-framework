package eu.bbmri_eric.quality.agent.server.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckType;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.server.CentralServerClient;
import eu.bbmri_eric.quality.agent.server.CentralServerClientFactory;
import eu.bbmri_eric.quality.agent.server.ManifestReviewService;
import eu.bbmri_eric.quality.agent.server.domain.Manifest;
import eu.bbmri_eric.quality.agent.server.domain.Server;
import eu.bbmri_eric.quality.agent.server.domain.ServerConnectionStatus;
import eu.bbmri_eric.quality.agent.server.dto.ManifestCheckChangeStatus;
import eu.bbmri_eric.quality.agent.server.dto.ManifestDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestFieldChangeDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionChangesDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionRef;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ManifestReviewServiceImplTest {

  @Autowired private ManifestReviewService reviewService;

  @Autowired private ServerRepository serverRepository;

  @Autowired private ManifestRepository manifestRepository;

  @MockitoBean private CentralServerClientFactory clientFactory;

  @MockitoBean private QualityCheckService qualityCheckService;

  private final CentralServerClient client = mock(CentralServerClient.class);
  private Server server;

  @BeforeEach
  void setUp() {
    server =
        new Server(
            "https://central.example.com",
            "Central",
            "client-id",
            "client-secret",
            ServerConnectionStatus.ACTIVE);
    server.setPublicKey(TestManifestSigner.publicKeyPem());
    server = serverRepository.save(server);
    when(clientFactory.createClient(
            anyString(), eq("https://central.example.com"), anyString(), anyString()))
        .thenReturn(client);
    stubRemoteChecks();
  }

  @Test
  void reviewVersion_nothingInstalled_allChecksAdded() {
    ManifestVersionChangesDto result = review();

    assertThat(result.getRemoteId()).isEqualTo(1L);
    assertThat(result.getName()).isEqualTo("Core checks");
    assertThat(result.getVersion()).isEqualTo(2);
    assertThat(result.getInstalledVersion()).isNull();
    assertThat(result.isUpToDate()).isFalse();
    assertThat(result.getFingerprint()).hasSize(64);
    assertThat(result.getChecks())
        .extracting(change -> change.getStatus())
        .containsExactly(ManifestCheckChangeStatus.ADDED);
  }

  @Test
  void reviewVersion_identicalChecksInstalled_unchangedAndUpToDate() {
    install(List.of(remoteCheck("Patient Count", "SELECT COUNT(*) FROM person")));

    ManifestVersionChangesDto result = review();

    assertThat(result.getInstalledVersion()).isEqualTo(2);
    assertThat(result.isUpToDate()).isTrue();
    assertThat(result.getChecks())
        .singleElement()
        .extracting(change -> change.getStatus())
        .isEqualTo(ManifestCheckChangeStatus.UNCHANGED);
    assertThat(result.getChecks().getFirst().getFieldChanges()).isEmpty();
  }

  @Test
  void reviewVersion_locallyEditedThreshold_changedWithFieldChange() {
    QualityCheckDTO installed = remoteCheck("Patient Count", "SELECT COUNT(*) FROM person");
    installed.setWarningThreshold(20);
    install(List.of(installed));

    ManifestVersionChangesDto result = review();

    assertThat(result.isUpToDate()).isFalse();
    assertThat(result.getChecks())
        .singleElement()
        .extracting(change -> change.getStatus())
        .isEqualTo(ManifestCheckChangeStatus.CHANGED);
    assertThat(fieldChangesOf(result))
        .singleElement()
        .extracting(ManifestFieldChangeDto::getInstalled)
        .isEqualTo("20");
    assertThat(fieldChangesOf(result))
        .singleElement()
        .extracting(ManifestFieldChangeDto::getPublished)
        .isEqualTo("10");
    assertThat(fieldChangesOf(result))
        .singleElement()
        .extracting(ManifestFieldChangeDto::getField)
        .isEqualTo("warningThreshold");
  }

  @Test
  void reviewVersion_changedEpsilonBudget_changedWithEpsilonFieldChange() {
    QualityCheckDTO installed = remoteCheck("Patient Count", "SELECT COUNT(*) FROM person");
    installed.setEpsilonBudget(1.0);
    install(List.of(installed));

    ManifestVersionChangesDto result = review();

    assertThat(result.isUpToDate()).isFalse();
    assertThat(result.getChecks().getFirst().getStatus())
        .isEqualTo(ManifestCheckChangeStatus.CHANGED);
    assertThat(fieldChangesOf(result))
        .singleElement()
        .extracting(ManifestFieldChangeDto::getField)
        .isEqualTo("epsilonBudget");
    assertThat(fieldChangesOf(result))
        .singleElement()
        .extracting(ManifestFieldChangeDto::getInstalled)
        .isEqualTo("1.0");
    assertThat(fieldChangesOf(result))
        .singleElement()
        .extracting(ManifestFieldChangeDto::getPublished)
        .isNull();
  }

  @Test
  void reviewVersion_installedQueryDiffers_changed() {
    install(List.of(remoteCheck("Patient Count", "SELECT COUNT(*) FROM patient")));

    ManifestVersionChangesDto result = review();

    assertThat(result.isUpToDate()).isFalse();
    assertThat(result.getChecks())
        .singleElement()
        .extracting(change -> change.getStatus())
        .isEqualTo(ManifestCheckChangeStatus.CHANGED);
    assertThat(result.getChecks().getFirst().getInstalledQuery())
        .isEqualTo("SELECT COUNT(*) FROM patient");
  }

  @Test
  void reviewVersion_installedCheckNoLongerPublished_removed() {
    install(List.of(remoteCheck("Patient Count", "SELECT COUNT(*) FROM person")));
    stubRemoteChecks(
        List.of(remoteCheck("Observation Completeness", "SELECT COUNT(*) FROM observation")));

    ManifestVersionChangesDto result = review();

    assertThat(result.getChecks())
        .filteredOn(change -> change.getStatus() == ManifestCheckChangeStatus.REMOVED)
        .singleElement()
        .extracting(change -> change.getName())
        .isEqualTo("Patient Count");
    assertThat(result.getChecks())
        .filteredOn(change -> change.getStatus() == ManifestCheckChangeStatus.ADDED)
        .singleElement()
        .extracting(change -> change.getName())
        .isEqualTo("Observation Completeness");
    assertThat(result.isUpToDate()).isFalse();
  }

  @Test
  void reviewVersion_riskyQuery_carriesLintWarnings() {
    stubRemoteChecks(
        List.of(remoteCheck("Targeted Count", "SELECT COUNT(*) FROM person WHERE person_id = 7")));

    ManifestVersionChangesDto result = review();

    assertThat(result.getChecks().getFirst().getWarnings())
        .anyMatch(warning -> warning.contains("patient identifier"));
  }

  @Test
  void reviewVersion_unknownServer_throwsEntityNotFound() {
    assertThatThrownBy(
            () -> reviewService.reviewVersion(new ManifestVersionRef("does-not-exist", 1L, 2)))
        .isInstanceOf(EntityNotFoundException.class);
  }

  @Test
  void reviewVersion_unknownVersion_throwsEntityNotFound() {
    assertThatThrownBy(() -> reviewService.reviewVersion(ref(99)))
        .isInstanceOf(EntityNotFoundException.class);
  }

  private ManifestVersionChangesDto review() {
    return reviewService.reviewVersion(ref(2));
  }

  private List<ManifestFieldChangeDto> fieldChangesOf(ManifestVersionChangesDto result) {
    return result.getChecks().getFirst().getFieldChanges();
  }

  private ManifestVersionRef ref(int version) {
    return new ManifestVersionRef(server.getId(), 1L, version);
  }

  private void stubRemoteChecks() {
    stubRemoteChecks(List.of(remoteCheck("Patient Count", "SELECT COUNT(*) FROM person")));
  }

  private void stubRemoteChecks(List<QualityCheckDTO> checks) {
    when(client.getManifest(1L))
        .thenReturn(
            new ManifestDto(1L, "Core checks", List.of(TestManifestSigner.signedVersion(42L, 2))));
    when(client.getManifestVersionQualityChecks(1L, 42L)).thenReturn(checks);
  }

  private void install(List<QualityCheckDTO> checks) {
    Manifest manifest = new Manifest(1L, "Core checks", server);
    manifest.setInstalledVersion(2);
    long id = 500L;
    for (QualityCheckDTO check : checks) {
      check.setId(id);
      manifest.addQualityCheckId(id);
      when(qualityCheckService.findById(id)).thenReturn(check);
      id++;
    }
    manifestRepository.save(manifest);
  }

  private QualityCheckDTO remoteCheck(String name, String query) {
    QualityCheckDTO check = new QualityCheckDTO();
    check.setName(name);
    check.setDescription("Description of " + name);
    check.setQuery(query);
    check.setType(QualityCheckType.SQL);
    check.setWarningThreshold(10);
    check.setErrorThreshold(30);
    return check;
  }
}
