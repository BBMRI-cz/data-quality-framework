package eu.bbmri_eric.quality.server.crypto.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.bbmri_eric.quality.server.common.EntityNotFoundException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.Signature;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Pkcs12KeyProviderTest {

  private static final String PASSWORD = "changeit";
  private static Path keyStoreFile;
  private static Path certOnlyKeyStoreFile;

  @TempDir static Path tempDir;

  @BeforeAll
  static void createKeyStores() throws Exception {
    keyStoreFile = tempDir.resolve("server.p12");
    certOnlyKeyStoreFile = tempDir.resolve("cert-only.p12");
    Path certificate = tempDir.resolve("server.cer");
    runKeytool(
        "-genkeypair",
        "-alias",
        "server",
        "-keyalg",
        "RSA",
        "-keysize",
        "2048",
        "-dname",
        "CN=test",
        "-validity",
        "1",
        "-keystore",
        keyStoreFile.toString(),
        "-storetype",
        "PKCS12",
        "-storepass",
        PASSWORD,
        "-keypass",
        PASSWORD);
    runKeytool(
        "-exportcert",
        "-alias",
        "server",
        "-keystore",
        keyStoreFile.toString(),
        "-storepass",
        PASSWORD,
        "-file",
        certificate.toString());
    runKeytool(
        "-importcert",
        "-alias",
        "certonly",
        "-noprompt",
        "-file",
        certificate.toString(),
        "-keystore",
        certOnlyKeyStoreFile.toString(),
        "-storetype",
        "PKCS12",
        "-storepass",
        PASSWORD);
  }

  @Test
  void loadKeys_withValidKeyStore_returnsMatchingKeyPairAndAliasAsKeyId() throws Exception {
    Pkcs12KeyProvider provider = newProvider(keyStoreFile, PASSWORD, "server");

    provider.loadKeys();

    assertEquals("server", provider.getKeyId());
    byte[] data = "payload".getBytes(StandardCharsets.UTF_8);
    Signature signer = Signature.getInstance("SHA256withRSA");
    signer.initSign(provider.getPrivateKey());
    signer.update(data);
    Signature verifier = Signature.getInstance("SHA256withRSA");
    verifier.initVerify(provider.getPublicKey());
    verifier.update(data);
    assertTrue(verifier.verify(signer.sign()));
  }

  @Test
  void loadKeys_withWrongPassword_throwsIllegalStateException() {
    Pkcs12KeyProvider provider = newProvider(keyStoreFile, "wrong-password", "server");

    IllegalStateException error = assertThrows(IllegalStateException.class, provider::loadKeys);

    assertTrue(error.getMessage().contains("Failed to load key store"));
  }

  @Test
  void loadKeys_withMissingFile_throwsIllegalStateException() {
    Pkcs12KeyProvider provider = newProvider(tempDir.resolve("missing.p12"), PASSWORD, "server");

    IllegalStateException error = assertThrows(IllegalStateException.class, provider::loadKeys);

    assertTrue(error.getMessage().contains("missing.p12"));
  }

  @Test
  void loadKeys_withAliasHoldingOnlyCertificate_throwsIllegalStateException() {
    Pkcs12KeyProvider provider = newProvider(certOnlyKeyStoreFile, PASSWORD, "certonly");

    IllegalStateException error = assertThrows(IllegalStateException.class, provider::loadKeys);

    assertTrue(error.getMessage().contains("does not reference a private key"));
  }

  @Test
  void loadKeys_withUnknownAlias_throwsIllegalStateException() {
    Pkcs12KeyProvider provider = newProvider(keyStoreFile, PASSWORD, "no-such-alias");

    IllegalStateException error = assertThrows(IllegalStateException.class, provider::loadKeys);

    assertTrue(error.getMessage().contains("does not reference a private key"));
  }

  @Test
  void loadKeys_withNoKeyPathConfigured_gettersThrowEntityNotFound() {
    Pkcs12KeyProvider provider = new Pkcs12KeyProvider("  ", PASSWORD, "server");

    provider.loadKeys();

    assertThrows(EntityNotFoundException.class, provider::getPrivateKey);
    assertThrows(EntityNotFoundException.class, provider::getPublicKey);
    assertThrows(EntityNotFoundException.class, provider::getKeyId);
  }

  private static Pkcs12KeyProvider newProvider(Path keyStore, String password, String alias) {
    return new Pkcs12KeyProvider(keyStore.toString(), password, alias);
  }

  private static void runKeytool(String... args) throws Exception {
    List<String> command = new ArrayList<>();
    command.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
    command.addAll(List.of(args));
    Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    int exitCode = process.waitFor();
    assertEquals(0, exitCode, "keytool failed: " + output);
  }
}
