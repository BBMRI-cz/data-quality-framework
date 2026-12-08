package eu.bbmri_eric.quality.server.crypto.impl;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.bbmri_eric.quality.server.crypto.KeyProvider;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.InvalidKeyException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.SignatureException;
import org.junit.jupiter.api.Test;

class SignatureServiceImplTest {

  private final KeyPair keyPair = generateRsaKeyPair();
  private final SignatureServiceImpl signatureService =
      new SignatureServiceImpl(new TestKeyProvider(keyPair), "SHA256withRSA");

  @Test
  void signAndVerify_shouldRoundTrip() throws Exception {
    byte[] data = "payload".getBytes(StandardCharsets.UTF_8);

    byte[] signature = signatureService.sign(data);

    assertTrue(signatureService.verify(data, signature, keyPair.getPublic()));
  }

  @Test
  void verify_shouldReturnFalseForTamperedData() throws Exception {
    byte[] data = "payload".getBytes(StandardCharsets.UTF_8);
    byte[] signature = signatureService.sign(data);

    assertFalse(
        signatureService.verify(
            "tampered".getBytes(StandardCharsets.UTF_8), signature, keyPair.getPublic()));
  }

  @Test
  void signAndVerify_shouldDeriveEcdsaAlgorithmForEcKey() throws Exception {
    KeyPair ecKeyPair = generateEcKeyPair();
    SignatureServiceImpl ecSignatureService =
        new SignatureServiceImpl(new TestKeyProvider(ecKeyPair), "");
    byte[] data = "payload".getBytes(StandardCharsets.UTF_8);

    byte[] signature = ecSignatureService.sign(data);

    assertTrue(verifyWithJdk("SHA256withECDSA", data, signature, ecKeyPair.getPublic()));
  }

  @Test
  void sign_shouldPropagateKeyProviderFailureWhenNoKeyIsConfigured() {
    SignatureServiceImpl unconfigured =
        new SignatureServiceImpl(new MissingKeyProvider(), "SHA256withRSA");

    assertThrows(
        IllegalStateException.class,
        () -> unconfigured.sign("payload".getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  void signAndVerify_shouldDeriveSha256WithRsaForRsaKeyWhenAlgorithmNotConfigured()
      throws Exception {
    SignatureServiceImpl service = new SignatureServiceImpl(new TestKeyProvider(keyPair), "");
    byte[] data = "payload".getBytes(StandardCharsets.UTF_8);

    byte[] signature = service.sign(data);

    assertTrue(verifyWithJdk("SHA256withRSA", data, signature, keyPair.getPublic()));
  }

  @Test
  void signAndVerify_shouldDeriveSha384AndSha512EcdsaByCurveSize() throws Exception {
    KeyPair ec384 = generateEcKeyPair(384);
    KeyPair ec521 = generateEcKeyPair(521);
    byte[] data = "payload".getBytes(StandardCharsets.UTF_8);

    byte[] signature384 = new SignatureServiceImpl(new TestKeyProvider(ec384), "").sign(data);
    byte[] signature521 = new SignatureServiceImpl(new TestKeyProvider(ec521), "").sign(data);

    assertTrue(verifyWithJdk("SHA384withECDSA", data, signature384, ec384.getPublic()));
    assertTrue(verifyWithJdk("SHA512withECDSA", data, signature521, ec521.getPublic()));
  }

  @Test
  void sign_shouldThrowForUnsupportedKeyTypeWhenAlgorithmNotConfigured() {
    SignatureServiceImpl service =
        new SignatureServiceImpl(new TestKeyProvider(generateDsaKeyPair()), "");

    IllegalStateException error =
        assertThrows(
            IllegalStateException.class,
            () -> service.sign("payload".getBytes(StandardCharsets.UTF_8)));

    assertTrue(error.getMessage().contains("Unsupported key algorithm: DSA"));
  }

  @Test
  void verify_shouldReturnFalseForSignatureProducedByAnotherKey() throws Exception {
    byte[] data = "payload".getBytes(StandardCharsets.UTF_8);
    byte[] signature = signatureService.sign(data);

    assertFalse(signatureService.verify(data, signature, generateRsaKeyPair().getPublic()));
  }

  @Test
  void verify_shouldThrowSignatureExceptionForMalformedSignatureBytes() {
    byte[] data = "payload".getBytes(StandardCharsets.UTF_8);

    assertThrows(
        SignatureException.class,
        () -> signatureService.verify(data, new byte[] {1, 2, 3}, keyPair.getPublic()));
  }

  @Test
  void sign_shouldThrowWhenConfiguredAlgorithmDoesNotMatchKeyType() {
    SignatureServiceImpl mismatched =
        new SignatureServiceImpl(new TestKeyProvider(keyPair), "SHA256withECDSA");

    assertThrows(
        InvalidKeyException.class,
        () -> mismatched.sign("payload".getBytes(StandardCharsets.UTF_8)));
  }

  private static boolean verifyWithJdk(
      String algorithm, byte[] data, byte[] signature, PublicKey publicKey)
      throws GeneralSecurityException {
    Signature verifier = Signature.getInstance(algorithm);
    verifier.initVerify(publicKey);
    verifier.update(data);
    return verifier.verify(signature);
  }

  private static KeyPair generateRsaKeyPair() {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);
      return generator.generateKeyPair();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static KeyPair generateEcKeyPair() {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
      generator.initialize(256);
      return generator.generateKeyPair();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static KeyPair generateEcKeyPair(int keySize) {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
      generator.initialize(keySize);
      return generator.generateKeyPair();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static KeyPair generateDsaKeyPair() {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("DSA");
      generator.initialize(2048);
      return generator.generateKeyPair();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static final class TestKeyProvider implements KeyProvider {
    private final KeyPair keyPair;

    private TestKeyProvider(KeyPair keyPair) {
      this.keyPair = keyPair;
    }

    @Override
    public PrivateKey getPrivateKey() {
      return keyPair.getPrivate();
    }

    @Override
    public PublicKey getPublicKey() {
      return keyPair.getPublic();
    }

    @Override
    public String getKeyId() {
      return "test-key";
    }
  }

  private static final class MissingKeyProvider implements KeyProvider {
    @Override
    public PrivateKey getPrivateKey() {
      throw new IllegalStateException("Cryptographic functionality is not setup");
    }

    @Override
    public PublicKey getPublicKey() {
      return null;
    }

    @Override
    public String getKeyId() {
      return null;
    }
  }
}
