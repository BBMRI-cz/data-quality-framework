package eu.bbmri_eric.quality.agent.dataquality.seeder;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;

class SeederRunnerTest {

  @Test
  void run_withMultipleSeeders_seedsEveryOne() {
    Seeder first = mock(Seeder.class);
    Seeder second = mock(Seeder.class);

    new SeederRunner(List.of(first, second)).run(mock(ApplicationArguments.class));

    verify(first).seed();
    verify(second).seed();
  }
}
