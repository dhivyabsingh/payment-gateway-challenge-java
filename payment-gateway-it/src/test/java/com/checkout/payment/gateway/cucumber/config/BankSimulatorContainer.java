package com.checkout.payment.gateway.cucumber.config;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

/**
 * Runs the Mountebank bank simulator in Docker with the same rules as docker-compose.yml. It
 * starts once and is shared by every scenario. The gateway itself runs in the test JVM.
 */
public final class BankSimulatorContainer {

  private static final int BANK_PORT = 8080;

  private static final GenericContainer<?> BANK_SIMULATOR =
      new GenericContainer<>("bbyars/mountebank:2.8.1")
          .withCopyFileToContainer(MountableFile.forHostPath("imposters/bank_simulator.ejs"),
              "/imposters/bank_simulator.ejs")
          .withCommand("--configfile", "/imposters/bank_simulator.ejs", "--allowInjection")
          .withExposedPorts(BANK_PORT)
          .waitingFor(Wait.forListeningPort());

  static {
    BANK_SIMULATOR.start();
  }

  private BankSimulatorContainer() {
  }

  public static String baseUrl() {
    return "http://" + BANK_SIMULATOR.getHost() + ":" + BANK_SIMULATOR.getMappedPort(BANK_PORT);
  }
}
