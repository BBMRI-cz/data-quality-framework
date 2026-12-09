package eu.bbmri_eric.quality.agent.dataquality;

import eu.bbmri_eric.quality.agent.common.CRUDService;
import eu.bbmri_eric.quality.agent.dataquality.dto.ObfuscatedReportDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportFilterDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportUpdateDTO;

public interface ReportService
    extends CRUDService<ReportDTO, ReportCreateDTO, ReportUpdateDTO, Long, ReportFilterDTO> {

  /**
   * Get a report by ID that has obfuscated values and is ready for sharing.
   *
   * @param id the report ID
   * @return the report as a DTO with obfuscated values safe for sharing
   */
  ObfuscatedReportDTO getObfuscatedById(Long id);

  /**
   * Records the first successful delivery of a report to a central server; later calls do nothing.
   *
   * @param id the report ID
   */
  void markShared(Long id);
}
