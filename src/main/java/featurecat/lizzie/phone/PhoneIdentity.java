package featurecat.lizzie.phone;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/**
 * Who this computer is to a paired phone: a key with its certificate, by which the phone knows the
 * computer, and a secret by which the computer knows the phone. The code on the screen carries the
 * certificate's fingerprint and the secret, so both sides are sure of each other without anyone in
 * between. A new identity shuts out every phone paired before.
 */
public final class PhoneIdentity {
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final int SECRET = 16;
  private static final byte VERSION = 1;

  private final PrivateKey key;
  private final Certificate certificate;
  private final byte[] secret;

  private PhoneIdentity(PrivateKey key, Certificate certificate, byte[] secret) {
    this.key = key;
    this.certificate = certificate;
    this.secret = secret;
  }

  public static PhoneIdentity create() {
    try {
      KeyPairGenerator keys = KeyPairGenerator.getInstance("EC");
      keys.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
      KeyPair pair = keys.generateKeyPair();
      byte[] secret = new byte[SECRET];
      RANDOM.nextBytes(secret);
      return new PhoneIdentity(pair.getPrivate(), certify(pair, Instant.now()), secret);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  /** The identity {@link #save} wrote. */
  public static PhoneIdentity load(String saved) throws GeneralSecurityException {
    String[] parts = saved.split("\\.");
    if (parts.length != 3) throw new GeneralSecurityException("Not a saved phone identity.");
    try {
      Base64.Decoder decoder = Base64.getDecoder();
      byte[] secret = decoder.decode(parts[2]);
      if (secret.length != SECRET) throw new GeneralSecurityException("Not a saved secret.");
      return new PhoneIdentity(
          KeyFactory.getInstance("EC")
              .generatePrivate(new PKCS8EncodedKeySpec(decoder.decode(parts[0]))),
          read(decoder.decode(parts[1])),
          secret);
    } catch (IllegalArgumentException e) {
      throw new GeneralSecurityException("Not a saved phone identity.", e);
    }
  }

  /** Everything of this identity in one line, for the system's credential store only. */
  public String save() {
    Base64.Encoder encoder = Base64.getEncoder();
    return String.join(
        ".",
        encoder.encodeToString(key.getEncoded()),
        encoder.encodeToString(encoded(certificate)),
        encoder.encodeToString(secret));
  }

  /** The name a phone knocks with. */
  String name() {
    return derived("name").substring(0, 8);
  }

  /** The password that signs the knock. */
  String password() {
    return derived("password").substring(0, 32);
  }

  /** What a phone says first inside the encrypted connection. */
  String key() {
    return derived("key");
  }

  /** Under which topic the notes between the two lie at a meeting point; it tells nobody more. */
  String topic() {
    return derived("topic").substring(0, 32);
  }

  /** Closes the notes at a meeting point. */
  Seal notes() {
    return new Seal(derived("notes"));
  }

  /**
   * Closes what is said through a meeting point during one call. Each side gave its part of the
   * name, so no call is like another and an old one means nothing any more.
   */
  Seal call(String phones, String ours) {
    return new Seal(derived("call " + phones + " " + ours));
  }

  private String derived(String use) {
    MessageDigest sha = sha256();
    sha.update(secret);
    return HexFormat.of().formatHex(sha.digest(use.getBytes(StandardCharsets.UTF_8)));
  }

  byte[] fingerprint() {
    return sha256().digest(encoded(certificate));
  }

  /**
   * What the code on the screen says after the app's address: where this computer can be reached
   * and how to be sure of it. {@code name} is what the computer calls itself.
   */
  public String code(int port, List<InetAddress> addresses, String name) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(VERSION);
    out.write(port >>> 8);
    out.write(port);
    out.writeBytes(fingerprint());
    out.writeBytes(secret);
    List<InetAddress> known = addresses.stream().filter(a -> a instanceof Inet4Address).toList();
    out.write(known.size());
    for (InetAddress address : known) out.writeBytes(address.getAddress());
    out.writeBytes(name.getBytes(StandardCharsets.UTF_8));
    return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
  }

  SSLContext context() throws GeneralSecurityException {
    char[] none = new char[0];
    try {
      KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
      store.load(null, none);
      store.setKeyEntry("lizzie", key, none, new Certificate[] {certificate});
      KeyManagerFactory keys =
          KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
      keys.init(store, none);
      SSLContext context = SSLContext.getInstance("DTLS");
      context.init(keys.getKeyManagers(), null, RANDOM);
      return context;
    } catch (java.io.IOException e) {
      throw new GeneralSecurityException(e);
    }
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static byte[] encoded(Certificate certificate) {
    try {
      return certificate.getEncoded();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static Certificate read(byte[] certificate) throws GeneralSecurityException {
    return CertificateFactory.getInstance("X.509")
        .generateCertificate(new ByteArrayInputStream(certificate));
  }

  /** A certificate signed by its own key; the JDK can read one but not write one. */
  static Certificate certify(KeyPair pair, Instant now) throws GeneralSecurityException {
    byte[] algorithm =
        der(0x30, new byte[] {6, 8, 0x2A, (byte) 0x86, 0x48, (byte) 0xCE, 0x3D, 4, 3, 2});
    byte[] name =
        der(
            0x30,
            der(
                0x31,
                der(
                    0x30,
                    new byte[] {6, 3, 0x55, 4, 3},
                    der(0x0C, "Lizzie".getBytes(StandardCharsets.UTF_8)))));
    byte[] body =
        der(
            0x30,
            der(0xA0, der(2, new byte[] {2})),
            der(2, new BigInteger(63, RANDOM).add(BigInteger.ONE).toByteArray()),
            algorithm,
            name,
            der(0x30, time(now.minus(1, ChronoUnit.DAYS)), time(now.plus(7300, ChronoUnit.DAYS))),
            name,
            pair.getPublic().getEncoded());
    Signature signer = Signature.getInstance("SHA256withECDSA");
    signer.initSign(pair.getPrivate(), RANDOM);
    signer.update(body);
    byte[] signature = signer.sign();
    byte[] bits = new byte[signature.length + 1];
    System.arraycopy(signature, 0, bits, 1, signature.length);
    return read(der(0x30, body, algorithm, der(3, bits)));
  }

  /** Dates are written with two digits for the year until 2049. */
  private static byte[] time(Instant when) {
    boolean near = when.atZone(ZoneOffset.UTC).getYear() < 2050;
    String text =
        DateTimeFormatter.ofPattern(near ? "yyMMddHHmmss'Z'" : "yyyyMMddHHmmss'Z'")
            .withZone(ZoneOffset.UTC)
            .format(when);
    return der(near ? 0x17 : 0x18, text.getBytes(StandardCharsets.US_ASCII));
  }

  private static byte[] der(int tag, byte[]... parts) {
    int length = 0;
    for (byte[] part : parts) length += part.length;
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(tag);
    if (length < 128) {
      out.write(length);
    } else if (length < 256) {
      out.write(0x81);
      out.write(length);
    } else {
      out.write(0x82);
      out.write(length >>> 8);
      out.write(length);
    }
    for (byte[] part : parts) out.writeBytes(part);
    return out.toByteArray();
  }
}
