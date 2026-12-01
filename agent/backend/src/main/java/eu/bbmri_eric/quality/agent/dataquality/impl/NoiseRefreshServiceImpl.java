package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.audit.AuditAction;
import eu.bbmri_eric.quality.agent.audit.Audited;
import eu.bbmri_eric.quality.agent.common.exception.EntityNotFoundException;
import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.NoiseRefreshService;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshPlanDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshRequestDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshValueDTO;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cost plan and recording of manual noise refresh requests (#866). The plan lists every published
 * value of the active checks with the epsilon a fresh draw costs under the same allocation the next
 * report performs, and flags the values the next report redraws anyway (never released or scheduled
 * period elapsed).
 */
@Service
@Transactional
public class NoiseRefreshServiceImpl implements NoiseRefreshService {

  private static final int SPENT_LOOKBACK_DAYS = 365;
  private static final int ENTITY_TOTALS_COUNT = 2;
  private static final String ENTITY_TOTALS_NAME = "Patient and sample totals";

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
  @Transactional(readOnly = true)
  public NoiseRefreshPlanDTO getPlan() {
    List<QualityCheckDTO> activeChecks =
        qualityCheckService.findAll().stream().filter(QualityCheckDTO::isActive).toList();
    PrivacyParameters parameters = PrivacyParameters.from(settingsService.getSettings());
    NoiseRefreshPolicy policy =
        new NoiseRefreshPolicy(LocalDateTime.now(clock), parameters.refreshPeriodDays());
    Map<Long, Double> epsilonByCheckId = allocatedEpsilon(activeChecks, parameters.epsilon());

    List<NoiseRefreshValueDTO> values = new ArrayList<>();
    ReleaseKeys releaseKeys = ReleaseKeys.of(activeChecks);
    for (QualityCheckDTO check : activeChecks) {
      NoiseRefreshValueDTO value = new NoiseRefreshValueDTO();
      value.setCheckId(check.getId());
      value.setName(check.getName());
      value.setEpsilon(epsilonByCheckId.get(check.getId()));
      value.setDrawDue(scheduledDrawDue(policy, releaseKeys.forCheck(check.getId())));
      values.add(value);
    }
    values.add(entityTotalsValue(policy, parameters.epsilon()));

    NoiseRefreshPlanDTO plan = new NoiseRefreshPlanDTO();
    plan.setValues(values);
    plan.setEpsilonSpentLast365Days(
        noiseLedgerRepository.sumEpsilonDrawnSince(policy.now().minusDays(SPENT_LOOKBACK_DAYS)));
    return plan;
  }

  @Audited(
      action = AuditAction.NOISE_REFRESH_REQUESTED,
      module = "dataquality",
      details = "Manual noise refresh requested")
  @Override
  public void requestRefresh(NoiseRefreshRequestDTO request) {
    List<QualityCheckDTO> allChecks = qualityCheckService.findAll();
    ReleaseKeys releaseKeys = ReleaseKeys.of(allChecks);
    List<Long> selectedCheckIds =
        request.getCheckIds() == null ? List.of() : List.copyOf(request.getCheckIds());
    selectedCheckIds.forEach(checkId -> requireCurrentCheck(releaseKeys, checkId));
    selectedKeys(releaseKeys, selectedCheckIds, request.isIncludeTotals())
        .forEach(noiseLedger::requestRefresh);
  }

  private static void requireCurrentCheck(ReleaseKeys releaseKeys, Long checkId) {
    if (!releaseKeys.isCurrentCheck(checkId)) {
      throw new EntityNotFoundException("Quality check not found: " + checkId);
    }
  }

  private static List<ReleaseKey> selectedKeys(
      ReleaseKeys releaseKeys, List<Long> selectedCheckIds, boolean includeTotals) {
    Stream<ReleaseKey> totals =
        includeTotals
            ? Stream.of(ReleaseKey.PATIENT_TOTAL, ReleaseKey.SAMPLE_TOTAL)
            : Stream.empty();
    return Stream.concat(selectedCheckIds.stream().map(releaseKeys::forCheck), totals).toList();
  }

  private NoiseRefreshValueDTO plannedValue(
      Long checkId, String name, double epsilon, NoiseRefreshPolicy policy, ReleaseKey key) {
    NoiseRefreshValueDTO value = new NoiseRefreshValueDTO();
    value.setCheckId(checkId);
    value.setName(name);
    value.setEpsilon(epsilon);
    value.setDrawDue(scheduledDrawDue(policy, key));
    return value;
  }

  private NoiseRefreshValueDTO entityTotalsValue(NoiseRefreshPolicy policy, double totalEpsilon) {
    NoiseRefreshValueDTO totals = new NoiseRefreshValueDTO();
    totals.setCheckId(null);
    totals.setName(ENTITY_TOTALS_NAME);
    totals.setEpsilon(ENTITY_TOTALS_COUNT * PrivacyBudget.epsilonPerEntityTotal(totalEpsilon));
    totals.setDrawDue(
        scheduledDrawDue(policy, ReleaseKey.PATIENT_TOTAL)
            || scheduledDrawDue(policy, ReleaseKey.SAMPLE_TOTAL));
    return totals;
  }

  /** Whether the next report draws fresh noise for the key without any new refresh request. */
  private boolean scheduledDrawDue(NoiseRefreshPolicy policy, ReleaseKey key) {
    PreviousRelease previous = noiseLedger.findLatestRelease(key).orElse(null);
    return policy.freshDrawDue(previous, Optional.empty());
  }

  private static Map<Long, Double> allocatedEpsilon(
      List<QualityCheckDTO> allChecks, double totalEpsilon) {
    List<Long> allCheckIds = allChecks.stream().map(QualityCheckDTO::getId).toList();
    Map<Long, Double> preferred =
        allChecks.stream()
            .filter(check -> check.getEpsilonBudget() != null)
            .collect(Collectors.toMap(QualityCheckDTO::getId, QualityCheckDTO::getEpsilonBudget));
    List<Double> epsilons =
        EpsilonAllocator.allocate(
            PrivacyBudget.epsilonForCheckResults(totalEpsilon), allCheckIds, preferred);
    return IntStream.range(0, allCheckIds.size())
        .boxed()
        .collect(Collectors.toMap(allCheckIds::get, epsilons::get));
  }
}
