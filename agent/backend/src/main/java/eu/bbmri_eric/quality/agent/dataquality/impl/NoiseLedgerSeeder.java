package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseDraw;
import eu.bbmri_eric.quality.agent.dataquality.domain.ReportStatus;
import eu.bbmri_eric.quality.agent.dataquality.privacy.HistoryEntry;
import eu.bbmri_eric.quality.agent.dataquality.privacy.NoiseHistory;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyBudget;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ResultHistoryRow;
import eu.bbmri_eric.quality.agent.dataquality.privacy.TotalsHistoryRow;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * One-time migration of report history into the append-only noise ledger. When the ledger is still
 * empty (fresh deployment on an existing database, or upgrade from a version that reconstructed
 * noise state from reports on every run), the current replayable release of every published count
 * is written as a seed row so reuse keeps working after reports are deleted. Afterwards the ledger
 * is the single source of truth and reports are never consulted again.
 */
@Slf4j
@Component
class NoiseLedgerSeeder {

  private final ReportRepository reportRepository;
  private final QualityCheckService qualityCheckService;
  private final NoiseLedgerRepository noiseLedgerRepository;

  NoiseLedgerSeeder(
      ReportRepository reportRepository,
      QualityCheckService qualityCheckService,
      NoiseLedgerRepository noiseLedgerRepository) {
    this.reportRepository = reportRepository;
    this.qualityCheckService = qualityCheckService;
    this.noiseLedgerRepository = noiseLedgerRepository;
  }

  /** Seeds the ledger from report history, but only while it is completely empty. */
  void seedIfEmpty() {
    if (noiseLedgerRepository.count() > 0) {
      return;
    }
    LocalDateTime now = LocalDateTime.now();
    List<NoiseDraw> seeds = new ArrayList<>(seedResults(now));
    seeds.addAll(seedTotals(now));
    if (!seeds.isEmpty()) {
      noiseLedgerRepository.saveAll(seeds);
      log.info("Seeded {} noise ledger row(s) from report history", seeds.size());
    }
  }

  private List<NoiseDraw> seedResults(LocalDateTime now) {
    Map<Long, String> queryByCheckId =
        ObfuscationStep.queriesByCheckId(qualityCheckService.findAll());
    Map<CheckSeriesKey, List<HistoryEntry>> seriesByKey = new LinkedHashMap<>();
    for (ResultHistoryRow row : reportRepository.findResultHistory(ReportStatus.GENERATED)) {
      if (!queryByCheckId.containsKey(row.checkId())) {
        continue;
      }
      seriesByKey
          .computeIfAbsent(new CheckSeriesKey(row.checkId(), row.stratum()), k -> new ArrayList<>())
          .add(row.toHistoryEntry());
    }
    List<NoiseDraw> seeds = new ArrayList<>();
    Set<MetricKey> seededKeys = new HashSet<>();
    int refreshThreshold = PrivacyBudget.refreshThreshold(ObfuscationStep.RESULT_SENSITIVITY);
    seriesByKey.forEach(
        (key, series) ->
            NoiseHistory.replay(series, refreshThreshold)
                .ifPresent(
                    previous -> {
                      String metricKey =
                          CheckHash.of(queryByCheckId.get(key.checkId()), key.checkId());
                      if (seededKeys.add(new MetricKey(metricKey, key.stratum()))) {
                        seeds.add(
                            new NoiseDraw(
                                metricKey,
                                key.stratum(),
                                previous.anchor(),
                                previous.published(),
                                previous.epsilon(),
                                ObfuscationStep.RESULT_SENSITIVITY,
                                null,
                                now,
                                null));
                      }
                    }));
    return seeds;
  }

  private List<NoiseDraw> seedTotals(LocalDateTime now) {
    List<TotalsHistoryRow> history = reportRepository.findTotalsHistory(ReportStatus.GENERATED);
    List<NoiseDraw> seeds = new ArrayList<>(2);
    seedTotal(
            history,
            ObfuscationStep.ENTITIES_METRIC_KEY,
            ObfuscationStep.PATIENT_SENSITIVITY,
            TotalsHistoryRow::numberOfEntities,
            TotalsHistoryRow::obfuscatedNumberOfEntities,
            now)
        .ifPresent(seeds::add);
    seedTotal(
            history,
            ObfuscationStep.SECONDARY_ENTITIES_METRIC_KEY,
            ObfuscationStep.SECONDARY_ENTITY_SENSITIVITY,
            TotalsHistoryRow::numberOfSecondaryEntities,
            TotalsHistoryRow::obfuscatedNumberOfSecondaryEntities,
            now)
        .ifPresent(seeds::add);
    return seeds;
  }

  private Optional<NoiseDraw> seedTotal(
      List<TotalsHistoryRow> history,
      String metricKey,
      int sensitivity,
      Function<TotalsHistoryRow, Integer> raw,
      Function<TotalsHistoryRow, Integer> published,
      LocalDateTime now) {
    List<HistoryEntry> series =
        history.stream()
            .map(
                row ->
                    new HistoryEntry(
                        raw.apply(row),
                        published.apply(row) == null ? null : published.apply(row).doubleValue(),
                        null))
            .toList();
    return NoiseHistory.replay(series, PrivacyBudget.refreshThreshold(sensitivity))
        .map(
            previous ->
                new NoiseDraw(
                    metricKey,
                    null,
                    previous.anchor(),
                    previous.published(),
                    null,
                    sensitivity,
                    ObfuscationStep.ENTITY_TOTAL_MECHANISM,
                    now,
                    null));
  }

  private record CheckSeriesKey(Long checkId, String stratum) {}

  private record MetricKey(String metricKey, String stratum) {}
}
