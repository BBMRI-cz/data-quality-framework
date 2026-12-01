package eu.bbmri_eric.quality.agent.dataquality.config;

import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseLedgerEntry;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import jakarta.annotation.PostConstruct;
import org.modelmapper.ModelMapper;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NoiseLedgerMapper {

  private final ModelMapper modelMapper;

  public NoiseLedgerMapper(ModelMapper modelMapper) {
    this.modelMapper = modelMapper;
  }

  @PostConstruct
  public void addMappings() {
    // Implicit matching would map the DTO's reportId onto the entity's generated id; skipping the
    // id keeps every ledger append a JPA insert.
    modelMapper
        .typeMap(NoiseDrawDTO.class, NoiseLedgerEntry.class)
        .addMappings(m -> m.skip(NoiseLedgerEntry::setId));
  }
}
