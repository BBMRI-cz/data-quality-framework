package eu.bbmri_eric.quality.agent.dataquality.seeder;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.ReportService;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.HistoryEntry;
import eu.bbmri_eric.quality.agent.dataquality.privacy.NoiseHistory;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyBudget;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKeys;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleasePolicy;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ResultHistoryRow;
import eu.bbmri_eric.quality.agent.dataquality.privacy.TotalsHistoryRow;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * One-time migration of report history into the append-only noise ledger. When the ledger is still
 * empty (fresh deployment on an existing database, or upgrade from a version that reconstructed
 * noise state from reports on every run), the current replayable release of every published count
 * is written as a seed row so reuse keeps working after reports are deleted. Afterwards the ledger
 * is the single source of truth and reports are never consulted again.
 */
@Slf4j
@Component
class NoiseLedgerSeeder implements Seeder {

  private static final List<TotalSeries> TOTAL_SERIES =
      List.of(
          new TotalSeries(
              ReleaseKey.PATIENT_TOTAL,
              ReleasePolicy.PATIENT_TOTAL_SENSITIVITY,
              TotalsHistoryRow::numberOfEntities,
              TotalsHistoryRow::obfuscatedNumberOfEntities),
          new TotalSeries(
              ReleaseKey.SAMPLE_TOTAL,
              ReleasePolicy.SAMPLE_TOTAL_SENSITIVITY,
              TotalsHistoryRow::numberOfSecondaryEntities,
              TotalsHistoryRow::obfuscatedNumberOfSecondaryEntities));

  private final ReportService reportService;
  private final QualityCheckService qualityCheckService;
  private final NoiseLedger noiseLedger;

  NoiseLedgerSeeder(
      ReportService reportService,
      QualityCheckService qualityCheckService,
      NoiseLedger noiseLedger) {
    this.reportService = reportService;
    this.qualityCheckService = qualityCheckService;
    this.noiseLedger = noiseLedger;
  }

  @Override
  @Transactional
  public void seed() {
    if (!noiseLedger.isEmpty()) {
      return;
    }
    ReleaseKeys releaseKeys = ReleaseKeys.of(qualityCheckService.findAll());
    List<NoiseDrawDTO> seeds = new ArrayList<>(seededCheckResults(releaseKeys));
    seeds.addAll(seededTotals());
    seeds.forEach(noiseLedger::append);
    if (!seeds.isEmpty()) {
      log.info("Seeded {} noise ledger row(s) from report history", seeds.size());
    }
  }

  private List<NoiseDrawDTO> seededCheckResults(ReleaseKeys releaseKeys) {
    int refreshThreshold = PrivacyBudget.refreshThreshold(ReleasePolicy.CHECK_RESULT_SENSITIVITY);
    return seriesByReleaseKey(releaseKeys).entrySet().stream()
        .flatMap(
            series ->
                NoiseHistory.replay(series.getValue(), refreshThreshold)
                    .map(previous -> checkResultSeed(series.getKey(), previous))
                    .stream())
        .toList();
  }

  /**
   * Published result history grouped per release key, newest first; history of removed checks is
   * skipped.
   */
  private Map<ReleaseKey, List<HistoryEntry>> seriesByReleaseKey(ReleaseKeys releaseKeys) {
    Map<ReleaseKey, List<HistoryEntry>> seriesByKey = new LinkedHashMap<>();
    Map<ReleaseKey, Long> ownerByKey = new HashMap<>();
    for (ResultHistoryRow row : reportService.findGeneratedResultHistory()) {
      if (!releaseKeys.isCurrentCheck(row.checkId())) {
        continue;
      }
      ReleaseKey key = releaseKeys.forCheck(row.checkId());
      // Two checks with the same query share one release; replaying their interleaved histories
      // as one series would be wrong, so the first check id seen for a key owns it and rows of
      // any other check id are skipped.
      Long ownerId = ownerByKey.putIfAbsent(key, row.checkId());
      if (ownerId == null || ownerId.equals(row.checkId())) {
        seriesByKey.computeIfAbsent(key, unused -> new ArrayList<>()).add(row.toHistoryEntry());
      }
    }
    return seriesByKey;
  }

  private List<NoiseDrawDTO> seededTotals() {
    List<TotalsHistoryRow> history = reportService.findGeneratedTotalsHistory();
    List<NoiseDrawDTO> seeds = new ArrayList<>(TOTAL_SERIES.size());
    for (TotalSeries series : TOTAL_SERIES) {
      totalSeed(history, series).ifPresent(seeds::add);
    }
    return seeds;
  }

  private Optional<NoiseDrawDTO> totalSeed(List<TotalsHistoryRow> history, TotalSeries series) {
    int refreshThreshold = PrivacyBudget.refreshThreshold(series.sensitivity());
    return NoiseHistory.replay(series.historyOf(history), refreshThreshold)
        .map(previous -> totalSeedRow(series.key(), previous, series.sensitivity()));
  }

  private NoiseDrawDTO checkResultSeed(ReleaseKey key, PreviousRelease previous) {
    NoiseDrawDTO seed = replayedSeed(key, previous);
    seed.setSensitivity(ReleasePolicy.CHECK_RESULT_SENSITIVITY);
    // Mechanism stays null: the mechanism of a seeded row is unknown (it predates the ledger)
    // and only fresh draws record theirs.
    return seed;
  }

  private NoiseDrawDTO totalSeedRow(ReleaseKey key, PreviousRelease previous, int sensitivity) {
    NoiseDrawDTO seed = replayedSeed(key, previous);
    seed.setSensitivity(sensitivity);
    seed.setMechanism(ReleasePolicy.ENTITY_TOTAL_MECHANISM);
    return seed;
  }

  private NoiseDrawDTO replayedSeed(ReleaseKey key, PreviousRelease previous) {
    NoiseDrawDTO seed = new NoiseDrawDTO();
    seed.setReleaseKey(key.value());
    seed.setRawValue(previous.anchor());
    seed.setReleasedValue(previous.published());
    seed.setEpsilon(previous.epsilon());
    return seed;
  }

  /** The identity and history projection of one entity total. */
  private record TotalSeries(
      ReleaseKey key,
      int sensitivity,
      Function<TotalsHistoryRow, Integer> raw,
      Function<TotalsHistoryRow, Integer> published) {

    private List<HistoryEntry> historyOf(List<TotalsHistoryRow> rows) {
      return rows.stream()
          .map(row -> toHistoryEntry(raw.apply(row), published.apply(row)))
          .toList();
    }

    private static HistoryEntry toHistoryEntry(Integer raw, Integer published) {
      return new HistoryEntry(raw, published == null ? null : published.doubleValue(), null);
    }
  }
}
