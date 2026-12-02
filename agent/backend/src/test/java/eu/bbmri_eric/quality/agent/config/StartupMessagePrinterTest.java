package eu.bbmri_eric.quality.agent.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.env.MockEnvironment;

/** Tests for the startup banner API status probe. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StartupMessagePrinterTest {

  @Autowired private StartupMessagePrinter startupMessagePrinter;

  @Autowired private ApplicationContext context;

  @Test
  void apiStatus_whenServerIsUp_returnsOk() {
    assertThat(startupMessagePrinter.apiStatus()).isEqualTo(StartupMessagePrinter.STATUS_OK);
  }

  @Test
  void apiStatus_whileRefusingTraffic_returnsOk() {
    try {
      AvailabilityChangeEvent.publish(context, ReadinessState.REFUSING_TRAFFIC);

      assertThat(startupMessagePrinter.apiStatus()).isEqualTo(StartupMessagePrinter.STATUS_OK);
    } finally {
      AvailabilityChangeEvent.publish(context, ReadinessState.ACCEPTING_TRAFFIC);
    }
  }

  @Test
  void apiStatus_withoutLocalServerPort_returnsFailed() {
    StartupMessagePrinter printer = new StartupMessagePrinter(new MockEnvironment(), null, null);

    assertThat(printer.apiStatus()).isEqualTo(StartupMessagePrinter.STATUS_FAILED);
  }
}
