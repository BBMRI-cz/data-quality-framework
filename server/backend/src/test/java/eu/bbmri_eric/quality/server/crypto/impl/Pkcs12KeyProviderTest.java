package eu.bbmri_eric.quality.server.crypto.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.bbmri_eric.quality.server.common.EntityNotFoundException;
import java.io.ByteArrayInputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Date;
import org.bouncycastle.asn1.ASN1EncodableVector;
import org.bouncycastle.asn1.ASN1Encoding;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.DERBitString;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.DERSequence;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.asn1.x509.TBSCertificate;
import org.bouncycastle.asn1.x509.Time;
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator;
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
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    KeyPair keyPair = generator.generateKeyPair();
    X509Certificate certificate = selfSignedCertificate(keyPair);

    KeyStore keyStore = KeyStore.getInstance("PKCS12");
    keyStore.load(null, null);
    keyStore.setKeyEntry(
        "server", keyPair.getPrivate(), PASSWORD.toCharArray(), new Certificate[] {certificate});
    keyStoreFile = store(keyStore, "server.p12");

    KeyStore certOnly = KeyStore.getInstance("PKCS12");
    certOnly.load(null, null);
    certOnly.setCertificateEntry("certonly", certificate);
    certOnlyKeyStoreFile = store(certOnly, "cert-only.p12");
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

  private static Path store(KeyStore keyStore, String fileName) throws Exception {
    Path file = tempDir.resolve(fileName);
    try (OutputStream out = Files.newOutputStream(file)) {
      keyStore.store(out, PASSWORD.toCharArray());
    }
    return file;
  }

  private static X509Certificate selfSignedCertificate(KeyPair keyPair) throws Exception {
    X500Name name = new X500Name("CN=test");
    AlgorithmIdentifier signatureAlgorithm =
        new AlgorithmIdentifier(PKCSObjectIdentifiers.sha256WithRSAEncryption, DERNull.INSTANCE);
    long now = System.currentTimeMillis();
    V3TBSCertificateGenerator tbs = new V3TBSCertificateGenerator();
    tbs.setSerialNumber(new ASN1Integer(BigInteger.ONE));
    tbs.setIssuer(name);
    tbs.setSubject(name);
    tbs.setStartDate(new Time(new Date(now - 60_000)));
    tbs.setEndDate(new Time(new Date(now + 86_400_000)));
    tbs.setSignature(signatureAlgorithm);
    tbs.setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(keyPair.getPublic().getEncoded()));
    TBSCertificate tbsCertificate = tbs.generateTBSCertificate();

    Signature signer = Signature.getInstance("SHA256withRSA");
    signer.initSign(keyPair.getPrivate());
    signer.update(tbsCertificate.getEncoded(ASN1Encoding.DER));
    ASN1EncodableVector certificate = new ASN1EncodableVector();
    certificate.add(tbsCertificate);
    certificate.add(signatureAlgorithm);
    certificate.add(new DERBitString(signer.sign()));

    return (X509Certificate)
        CertificateFactory.getInstance("X.509")
            .generateCertificate(
                new ByteArrayInputStream(new DERSequence(certificate).getEncoded()));
  }
}
