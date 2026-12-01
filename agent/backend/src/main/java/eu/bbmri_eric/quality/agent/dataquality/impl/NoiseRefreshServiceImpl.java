package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.audit.AuditAction;
import eu.bbmri_eric.quality.agent.audit.Audited;
import eu.bbmri_eric.quality.agent.common.exception.EntityNotFoundException;
import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.NoiseRefreshService;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshPreviewDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshRequestDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.EpsilonAllocator;
import eu.bbmri_eric.quality.agent.dataquality.privacy.NoiseRefreshPolicy;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyBudget;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyParameters;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKeys;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cost calculation and recording of manual noise refresh requests (#866). The cost is the epsilon
 * fresh draws would spend under the same epsilon allocation the next report performs; keys that
 * already drew on the current day cost nothing, because the one-draw-per-day cap reuses their value
 * whatever the admin requests.
 */
@Service
@Transactional
public class NoiseRefreshServiceImpl implements NoiseRefreshService {

  private static final int SPENT_LOOKBACK_DAYS = 365;

  private final QualityCheckService qualityCheckService;
  private final SettingsService settingsService;
  private final NoiseLedger noiseLedger;
  private final NoiseLedgerRepository noiseLedgerRepository;
  private final Clock clock;

  NoiseRefreshServiceImpl(
      QualityCheckService qualityCheckService,
      SettingsService settingsService,
      NoiseLedger noiseLedger,
      NoiseLedgerRepository noiseLedgerRepository,
      Clock clock) {
    this.qualityCheckService = qualityCheckService;
    this.settingsService = settingsService;
    this.noiseLedger = noiseLedger;
    this.noiseLedgerRepository = noiseLedgerRepository;
    this.clock = clock;
  }

  @Override
  public NoiseRefreshPreviewDTO previewRefresh(NoiseRefreshRequestDTO request) {
    return preview(scope(request));
  }

  @Audited(
      action = AuditAction.NOISE_REFRESH_REQUESTED,
      module = "dataquality",
      details = "Manual noise refresh requested")
  @Override
  public NoiseRefreshPreviewDTO requestRefresh(NoiseRefreshRequestDTO request) {
    RefreshScope scope = scope(request);
    scope.selectedKeys().forEach(noiseLedger::requestRefresh);
    return preview(scope);
  }

  /** The selected checks and totals; unknown check ids are rejected. */
  private RefreshScope scope(NoiseRefreshRequestDTO request) {
    List<QualityCheckDTO> allChecks = qualityCheckService.findAll();
    ReleaseKeys releaseKeys = ReleaseKeys.of(allChecks);
    List<Long> selectedCheckIds =
        request.getCheckIds() == null ? List.of() : List.copyOf(request.getCheckIds());
    selectedCheckIds.forEach(checkId -> requireCurrentCheck(releaseKeys, checkId));
    return new RefreshScope(allChecks, selectedCheckIds, request.isIncludeTotals());
  }

  private static void requireCurrentCheck(ReleaseKeys releaseKeys, Long checkId) {
    if (!releaseKeys.isCurrentCheck(checkId)) {
      throw new EntityNotFoundException("Quality check not found: " + checkId);
    }
  }

  private NoiseRefreshPreviewDTO preview(RefreshScope scope) {
    PrivacyParameters parameters = PrivacyParameters.from(settingsService.getSettings());
    NoiseRefreshPolicy policy =
        new NoiseRefreshPolicy(LocalDateTime.now(clock), parameters.refreshPeriodDays());
    Map<Long, Double> epsilonByCheckId = allocatedEpsilon(scope, parameters.epsilon());
    double epsilonPerTotal = PrivacyBudget.epsilonPerEntityTotal(parameters.epsilon());

    int releaseCount = 0;
    double epsilonCost = 0.0;
    for (Long checkId : scope.selectedCheckIds()) {
      if (willRedraw(policy, scope.releaseKeys().forCheck(checkId))) {
        releaseCount++;
        epsilonCost += epsilonByCheckId.get(checkId);
      }
    }
    if (scope.includeTotals()) {
      for (ReleaseKey totalKey : List.of(ReleaseKey.PATIENT_TOTAL, ReleaseKey.SAMPLE_TOTAL)) {
        if (willRedraw(policy, totalKey)) {
          releaseCount++;
          epsilonCost += epsilonPerTotal;
        }
      }
    }

    NoiseRefreshPreviewDTO preview = new NoiseRefreshPreviewDTO();
    preview.setReleaseCount(releaseCount);
    preview.setEpsilonCost(epsilonCost);
    preview.setEpsilonSpentLast365Days(
        noiseLedgerRepository.sumEpsilonDrawnSince(policy.now().minusDays(SPENT_LOOKBACK_DAYS)));
    return preview;
  }

  /**
   * Whether the key would draw fresh noise in the next report, assuming this refresh request lands
   * now. A key drawn today never redraws (same-day cap); every other key redraws, because either
   * the request or an elapsed period triggers it.
   */
  private boolean willRedraw(NoiseRefreshPolicy policy, ReleaseKey key) {
    PreviousRelease previous = noiseLedger.findLatestRelease(key).orElse(null);
    Optional<LocalDateTime> hypotheticalRequest =
        previous == null ? Optional.empty() : Optional.of(policy.now());
    return policy.freshDrawDue(previous, hypotheticalRequest);
  }

  private static Map<Long, Double> allocatedEpsilon(RefreshScope scope, double totalEpsilon) {
    List<Long> allCheckIds = scope.allChecks().stream().map(QualityCheckDTO::getId).toList();
    Map<Long, Double> preferred =
        scope.allChecks().stream()
            .filter(check -> check.getEpsilonBudget() != null)
            .collect(Collectors.toMap(QualityCheckDTO::getId, QualityCheckDTO::getEpsilonBudget));
    List<Double> epsilons =
        EpsilonAllocator.allocate(
            PrivacyBudget.epsilonForCheckResults(totalEpsilon), allCheckIds, preferred);
    return IntStream.range(0, allCheckIds.size())
        .boxed()
        .collect(Collectors.toMap(allCheckIds::get, epsilons::get));
  }

  /**
   * The validated selection; release keys and per-check budgets derive from the same check list.
   */
  private record RefreshScope(
      List<QualityCheckDTO> allChecks, List<Long> selectedCheckIds, boolean includeTotals) {

    ReleaseKeys releaseKeys() {
      return ReleaseKeys.of(allChecks);
    }

    List<ReleaseKey> selectedKeys() {
      Stream<ReleaseKey> totals =
          includeTotals
              ? Stream.of(ReleaseKey.PATIENT_TOTAL, ReleaseKey.SAMPLE_TOTAL)
              : Stream.empty();
      return Stream.concat(selectedCheckIds.stream().map(releaseKeys()::forCheck), totals).toList();
    }
  }
}
