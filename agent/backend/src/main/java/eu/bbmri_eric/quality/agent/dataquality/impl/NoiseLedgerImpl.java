package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseLedgerEntry;
import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseRefreshRequest;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;

@Service
class NoiseLedgerImpl implements NoiseLedger {

  private final NoiseLedgerRepository noiseLedgerRepository;
  private final NoiseRefreshRequestRepository noiseRefreshRequestRepository;
  private final ModelMapper modelMapper;
  private final Clock clock;

  NoiseLedgerImpl(
      NoiseLedgerRepository noiseLedgerRepository,
      NoiseRefreshRequestRepository noiseRefreshRequestRepository,
      ModelMapper modelMapper,
      Clock clock) {
    this.noiseLedgerRepository = noiseLedgerRepository;
    this.noiseRefreshRequestRepository = noiseRefreshRequestRepository;
    this.modelMapper = modelMapper;
    this.clock = clock;
  }

  @Override
  public Optional<PreviousRelease> findLatestRelease(ReleaseKey key) {
    return noiseLedgerRepository
        .findFirstByReleaseKeyOrderByIdDesc(key.value())
        .map(
            entry ->
                new PreviousRelease(
                    entry.getReleasedValue(), entry.getEpsilon(), entry.getDrawnAt()));
  }

  @Override
  public void append(NoiseDrawDTO draw) {
    NoiseLedgerEntry entry = modelMapper.map(draw, NoiseLedgerEntry.class);
    entry.setDrawnAt(LocalDateTime.now(clock));
    noiseLedgerRepository.save(entry);
    consumeRefreshRequest(draw.getReleaseKey());
  }

  @Override
  public boolean hasRefreshRequest(ReleaseKey key) {
    return noiseRefreshRequestRepository.existsById(key.value());
  }

  @Override
  public void requestRefresh(ReleaseKey key) {
    NoiseRefreshRequest request =
        noiseRefreshRequestRepository
            .findById(key.value())
            .orElseGet(() -> new NoiseRefreshRequest(key.value()));
    request.setRequestedAt(LocalDateTime.now(clock));
    noiseRefreshRequestRepository.save(request);
  }

  /** A fresh draw satisfies the pending request of its key, whatever the stored timestamps say. */
  private void consumeRefreshRequest(String releaseKey) {
    if (noiseRefreshRequestRepository.existsById(releaseKey)) {
      noiseRefreshRequestRepository.deleteById(releaseKey);
    }
  }
}
