package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseLedgerEntry;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import java.time.LocalDateTime;
import java.util.Optional;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;

@Service
class NoiseLedgerImpl implements NoiseLedger {

  private final NoiseLedgerRepository noiseLedgerRepository;
  private final ModelMapper modelMapper;

  NoiseLedgerImpl(NoiseLedgerRepository noiseLedgerRepository, ModelMapper modelMapper) {
    this.noiseLedgerRepository = noiseLedgerRepository;
    this.modelMapper = modelMapper;
  }

  @Override
  public Optional<PreviousRelease> findLatestRelease(ReleaseKey key) {
    return noiseLedgerRepository
        .findFirstByReleaseKeyOrderByIdDesc(key.value())
        .map(
            entry ->
                new PreviousRelease(
                    entry.getReleasedValue(), entry.getRawValue(), entry.getEpsilon()));
  }

  @Override
  public void append(NoiseDrawDTO draw) {
    NoiseLedgerEntry entry = modelMapper.map(draw, NoiseLedgerEntry.class);
    entry.setDrawnAt(LocalDateTime.now());
    noiseLedgerRepository.save(entry);
  }

  @Override
  public boolean isEmpty() {
    return noiseLedgerRepository.count() == 0;
  }
}
