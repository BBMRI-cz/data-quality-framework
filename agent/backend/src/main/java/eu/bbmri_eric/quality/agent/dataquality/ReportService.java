package eu.bbmri_eric.quality.agent.dataquality;

import eu.bbmri_eric.quality.agent.common.CRUDService;
import eu.bbmri_eric.quality.agent.dataquality.dto.ObfuscatedReportDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportFilterDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportUpdateDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ResultHistoryRow;
import eu.bbmri_eric.quality.agent.dataquality.privacy.TotalsHistoryRow;
import java.util.List;

public interface ReportService
    extends CRUDService<ReportDTO, ReportCreateDTO, ReportUpdateDTO, Long, ReportFilterDTO> {

  /**
   * Get a report by ID that has obfuscated values and is ready for sharing.
   *
   * @param id the report ID
   * @return the report as a DTO with obfuscated values safe for sharing
   */
  ObfuscatedReportDTO getObfuscatedById(Long id);

  /** Published history used to seed the noise ledger: check results, newest report first. */
  List<ResultHistoryRow> findGeneratedResultHistory();

  /** Published history used to seed the noise ledger: entity totals, newest report first. */
  List<TotalsHistoryRow> findGeneratedTotalsHistory();
}
