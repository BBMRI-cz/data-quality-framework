package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.quality.server.dataquality.domain.Agent;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.server.dataquality.dto.AgentRegistrationRequest;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckResultDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportCreateRequest;
import eu.bbmri_eric.quality.server.user.impl.UserRepository;
import eu.bbmri_eric.quality.server.util.IntegrationTest;
import jakarta.persistence.LockModeType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.http.MediaType;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
@AutoConfigureMockMvc
class ConcurrencyTest {

  private static final Logger log = LoggerFactory.getLogger(ConcurrencyTest.class);
  private static final int THREAD_COUNT = 10;
  // more than the Hikari pool size (10) so the test also proves there is no pool exhaustion
  private static final int REPORT_THREAD_COUNT = 12;
  private static final int TIMEOUT_SECONDS = 30;

  @Autowired private MockMvc mockMvc;
  @Autowired private JsonMapper objectMapper;
  @Autowired private AgentRepository agentRepository;
  @Autowired private ReportRepository reportRepository;
  @Autowired private QualityCheckRepository qualityCheckRepository;
  @Autowired private UserRepository userRepository;
  @Autowired private PasswordEncoder passwordEncoder;

  @Test
  void concurrentReRegistrations_shouldSerializePasswordRotation() throws Exception {
    String agentId = UUID.randomUUID().toString();
    String agentIp = "192.168.50.1";
    AgentRegistrationRequest request = new AgentRegistrationRequest(agentId);
    mockMvc
        .perform(
            post("/api/v1/agents")
                .with(
                    mockHttpServletRequest -> {
                      mockHttpServletRequest.setRemoteAddr(agentIp);
                      return mockHttpServletRequest;
                    })
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isCreated());

    CountDownLatch startLatch = new CountDownLatch(1);
    CountDownLatch endLatch = new CountDownLatch(THREAD_COUNT);
    Set<String> returnedPasswords = ConcurrentHashMap.newKeySet();
    AtomicInteger reRegisteredCount = new AtomicInteger(0);
    ExecutorService executorService =
        new DelegatingSecurityContextExecutorService(Executors.newFixedThreadPool(THREAD_COUNT));

    try {
      for (int i = 0; i < THREAD_COUNT; i++) {
        executorService.submit(
            () -> {
              try {
                startLatch.await();
                String body =
                    mockMvc
                        .perform(
                            post("/api/v1/agents")
                                .with(
                                    mockHttpServletRequest -> {
                                      mockHttpServletRequest.setRemoteAddr(agentIp);
                                      return mockHttpServletRequest;
                                    })
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
                returnedPasswords.add(
                    objectMapper.readTree(body).at("/user/temporaryPassword").asText());
                reRegisteredCount.incrementAndGet();
              } catch (Exception e) {
                log.error("Agent re-registration failed", e);
              } finally {
                endLatch.countDown();
              }
            });
      }

      startLatch.countDown();
      assertTrue(endLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));

      assertEquals(THREAD_COUNT, reRegisteredCount.get());
      assertEquals(THREAD_COUNT, returnedPasswords.size());
      String storedPassword = userRepository.findByAgentId(agentId).orElseThrow().getPassword();
      long matchingPasswords =
          returnedPasswords.stream()
              .filter(password -> passwordEncoder.matches(password, storedPassword))
              .count();
      assertEquals(1, matchingPasswords);
    } finally {
      executorService.shutdown();
    }
  }

  @Test
  void findByIdForUpdate_shouldUsePessimisticWriteLock() throws NoSuchMethodException {
    Method method = AgentRepository.class.getDeclaredMethod("findByIdForUpdate", String.class);
    Lock lock = method.getAnnotation(Lock.class);
    assertNotNull(lock);
    assertEquals(LockModeType.PESSIMISTIC_WRITE, lock.value());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void concurrentAgentRegistration_shouldCreateAllAgentsSuccessfully() throws Exception {
    long initialAgentCount = agentRepository.count();
    log.info("Initial agent count: {}", initialAgentCount);

    CountDownLatch startLatch = new CountDownLatch(1);
    CountDownLatch endLatch = new CountDownLatch(THREAD_COUNT);
    Set<String> registeredAgentIds = ConcurrentHashMap.newKeySet();
    AtomicInteger successCount = new AtomicInteger(0);
    ExecutorService executorService =
        new DelegatingSecurityContextExecutorService(Executors.newFixedThreadPool(THREAD_COUNT));

    try {
      for (int i = 0; i < THREAD_COUNT; i++) {
        int finalI = i;
        executorService.submit(
            () -> {
              try {
                startLatch.await();
                String agentId = UUID.randomUUID().toString();
                AgentRegistrationRequest request = new AgentRegistrationRequest(agentId, "1.0.0");

                mockMvc
                    .perform(
                        post("/api/v1/agents")
                            .with(
                                mockHttpServletRequest -> {
                                  mockHttpServletRequest.setRemoteAddr(
                                      "192.168.1.%d".formatted(finalI));
                                  return mockHttpServletRequest;
                                })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated());

                registeredAgentIds.add(agentId);
                successCount.incrementAndGet();
              } catch (Exception e) {
                log.error("Agent registration failed", e);
              } finally {
                endLatch.countDown();
              }
            });
      }

      startLatch.countDown();
      assertTrue(endLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));

      long finalAgentCount = agentRepository.count();
      log.info(
          "Final agent count: {}, New agents: {}",
          finalAgentCount,
          finalAgentCount - initialAgentCount);

      assertEquals(THREAD_COUNT, successCount.get());
      assertEquals(THREAD_COUNT, registeredAgentIds.size());
      assertEquals(initialAgentCount + THREAD_COUNT, finalAgentCount);
    } finally {
      executorService.shutdown();
    }
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void concurrentQualityCheckReads_shouldReturnConsistentData() throws Exception {
    long initialQualityCheckCount = qualityCheckRepository.count();
    log.info("Initial quality check count: {}", initialQualityCheckCount);

    qualityCheckRepository.save(new QualityCheck("QC 1", "Description 1", 0.8, 0.5));
    qualityCheckRepository.save(new QualityCheck("QC 2", "Description 2", 0.7, 0.4));
    qualityCheckRepository.save(new QualityCheck("QC 3", "Description 3", 0.9, 0.6));

    long afterSetupCount = qualityCheckRepository.count();
    log.info(
        "Quality checks after setup: {}, Added: {}",
        afterSetupCount,
        afterSetupCount - initialQualityCheckCount);

    CountDownLatch startLatch = new CountDownLatch(1);
    CountDownLatch endLatch = new CountDownLatch(THREAD_COUNT);
    AtomicInteger successfulReads = new AtomicInteger(0);
    ExecutorService executorService =
        new DelegatingSecurityContextExecutorService(Executors.newFixedThreadPool(THREAD_COUNT));

    try {
      for (int i = 0; i < THREAD_COUNT; i++) {
        executorService.submit(
            () -> {
              try {
                startLatch.await();
                mockMvc.perform(get("/api/v1/quality-checks")).andExpect(status().isOk());
                successfulReads.incrementAndGet();
              } catch (Exception e) {
                log.error("Quality check read failed", e);
              } finally {
                endLatch.countDown();
              }
            });
      }
      startLatch.countDown();
      assertTrue(endLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
      log.info("Successful reads: {} out of {}", successfulReads.get(), THREAD_COUNT);
      assertEquals(THREAD_COUNT, successfulReads.get());
    } finally {
      executorService.shutdown();
    }
  }

  @Test
  @WithUserDetails("admin")
  void concurrentFirstReportsWithSameNewCheckHashes_shouldStoreAllReports() throws Exception {
    String firstHash = randomCheckHash();
    String secondHash = randomCheckHash();
    List<String> agentIds = new ArrayList<>();
    for (int i = 0; i < REPORT_THREAD_COUNT; i++) {
      agentIds.add(agentRepository.save(new Agent(UUID.randomUUID().toString())).getId());
    }
    long initialQualityCheckCount = qualityCheckRepository.count();

    CountDownLatch startLatch = new CountDownLatch(1);
    CountDownLatch endLatch = new CountDownLatch(REPORT_THREAD_COUNT);
    AtomicInteger successCount = new AtomicInteger(0);
    ExecutorService executorService =
        new DelegatingSecurityContextExecutorService(
            Executors.newFixedThreadPool(REPORT_THREAD_COUNT));

    try {
      for (int i = 0; i < agentIds.size(); i++) {
        String agentId = agentIds.get(i);
        List<QualityCheckResultDTO> results =
            i % 2 == 0
                ? List.of(resultFor(firstHash), resultFor(secondHash))
                : List.of(resultFor(secondHash), resultFor(firstHash));
        executorService.submit(
            () -> {
              try {
                startLatch.await();
                ReportCreateRequest request = new ReportCreateRequest(results);
                mockMvc
                    .perform(
                        post("/api/v1/agents/{agentId}/reports", agentId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated());
                successCount.incrementAndGet();
              } catch (Exception e) {
                log.error("Report submission failed", e);
              } finally {
                endLatch.countDown();
              }
            });
      }

      startLatch.countDown();
      assertTrue(endLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));

      assertEquals(REPORT_THREAD_COUNT, successCount.get());
      for (String agentId : agentIds) {
        assertEquals(
            1, reportRepository.findByAgentId(agentId, Pageable.unpaged()).getTotalElements());
      }
      assertEquals(initialQualityCheckCount + 2, qualityCheckRepository.count());
      assertTrue(qualityCheckRepository.findByVersions_Hash(firstHash).isPresent());
      assertTrue(qualityCheckRepository.findByVersions_Hash(secondHash).isPresent());
    } finally {
      executorService.shutdown();
    }
  }

  private static String randomCheckHash() {
    return "%s%s"
        .formatted(
            UUID.randomUUID().toString().replace("-", ""),
            UUID.randomUUID().toString().replace("-", ""));
  }

  private static QualityCheckResultDTO resultFor(String hash) {
    return new QualityCheckResultDTO(hash, "Concurrent check", 0.5);
  }
}
