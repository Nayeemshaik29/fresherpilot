package in.fresherpilot.notify;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

class WebPushCryptoTest {

	private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

	@Test
	void encryptedMessageDecryptsWithTheBrowserKeysAndHasTheRfc8188Header() throws Exception {
		KeyPair ua = WebPushCrypto.newKeyPair(); // the browser's subscription keys
		byte[] uaPublic = WebPushCrypto.encodePublic((ECPublicKey) ua.getPublic());
		byte[] auth = new byte[16];
		new java.security.SecureRandom().nextBytes(auth);
		String message = "{\"title\":\"Hi\",\"body\":\"3 new jobs · Learn: Docker\"}";

		byte[] body = WebPushCrypto.encrypt(message.getBytes(StandardCharsets.UTF_8), uaPublic, auth);

		ByteBuffer b = ByteBuffer.wrap(body);
		byte[] salt = new byte[16];
		b.get(salt);
		assertThat(b.getInt()).isEqualTo(4096);
		int idLen = b.get() & 0xff;
		assertThat(idLen).isEqualTo(65);
		byte[] asPublic = new byte[idLen];
		b.get(asPublic);
		byte[] ciphertext = Arrays.copyOfRange(body, b.position(), body.length);

		assertThat(decrypt(ciphertext, salt, asPublic, (ECPrivateKey) ua.getPrivate(), uaPublic, auth)).isEqualTo(message);

		// Fixture for an independent check with the reference implementation (http_ece), see docs/runbook.md.
		Path out = Path.of("target", "webpush-fixture.json");
		Files.createDirectories(out.getParent());
		Files.writeString(out, "{\"body\":\"" + B64.encodeToString(body) + "\",\"uaPrivate\":\""
				+ B64.encodeToString(toFixed32(((ECPrivateKey) ua.getPrivate()).getS())) + "\",\"uaPublic\":\"" + B64.encodeToString(uaPublic)
				+ "\",\"auth\":\"" + B64.encodeToString(auth) + "\",\"plaintext\":\"" + B64.encodeToString(message.getBytes(StandardCharsets.UTF_8)) + "\"}");
	}

	@Test
	void vapidJwtIsAValidEs256SignatureWithTheRightClaims() throws Exception {
		KeyPair vapid = WebPushCrypto.newKeyPair();
		String pub = B64.encodeToString(WebPushCrypto.encodePublic((ECPublicKey) vapid.getPublic()));
		String header = WebPushCrypto.vapidAuthorization("https://fcm.googleapis.com", "https://fresherpilot.pages.dev", 1_900_000_000L,
				vapid.getPrivate(), pub);
		assertThat(header).startsWith("vapid t=").endsWith(", k=" + pub);
		String jwt = header.substring("vapid t=".length(), header.indexOf(','));
		String[] parts = jwt.split("\\.");
		assertThat(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8))
			.isEqualTo("{\"aud\":\"https://fcm.googleapis.com\",\"exp\":1900000000,\"sub\":\"https://fresherpilot.pages.dev\"}");
		Signature v = Signature.getInstance("SHA256withECDSAinP1363Format");
		v.initVerify(vapid.getPublic());
		v.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
		assertThat(v.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
	}

	@Test
	void onlyKnownPushServicesAreAllowed() {
		assertThat(WebPushSender.allowedEndpoint("https://fcm.googleapis.com/fcm/send/abc")).isTrue();
		assertThat(WebPushSender.allowedEndpoint("https://updates.push.services.mozilla.com/wpush/v2/x")).isTrue();
		assertThat(WebPushSender.allowedEndpoint("https://web.push.apple.com/QAbc")).isTrue();
		assertThat(WebPushSender.allowedEndpoint("http://fcm.googleapis.com/fcm/send/abc")).isFalse();
		assertThat(WebPushSender.allowedEndpoint("https://fcm.googleapis.com.evil.com/x")).isFalse();
		assertThat(WebPushSender.allowedEndpoint("https://fcm.googleapis.com:8443/x")).isFalse();
		assertThat(WebPushSender.allowedEndpoint("https://user@fcm.googleapis.com/x")).isFalse();
		assertThat(WebPushSender.allowedEndpoint("https://169.254.169.254/latest/meta-data")).isFalse();
		assertThat(WebPushSender.allowedEndpoint("not a url")).isFalse();
	}

	/** RFC 8291 decryption, written from the spec as the browser does it. */
	private static String decrypt(byte[] ct, byte[] salt, byte[] asPublic, ECPrivateKey uaPrivate, byte[] uaPublic, byte[] auth) throws Exception {
		KeyAgreement ka = KeyAgreement.getInstance("ECDH");
		ka.init(uaPrivate);
		ka.doPhase(WebPushCrypto.decodePublic(asPublic), true);
		byte[] ecdh = ka.generateSecret();
		byte[] prkKey = WebPushCrypto.hmac(auth, ecdh);
		byte[] ikm = WebPushCrypto.hmac(prkKey, WebPushCrypto.concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublic, asPublic, new byte[] { 1 }));
		byte[] prk = WebPushCrypto.hmac(salt, ikm);
		byte[] cek = Arrays.copyOf(WebPushCrypto.hmac(prk, WebPushCrypto.concat("Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), new byte[] { 1 })), 16);
		byte[] nonce = Arrays.copyOf(WebPushCrypto.hmac(prk, WebPushCrypto.concat("Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), new byte[] { 1 })), 12);
		Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
		c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
		byte[] padded = c.doFinal(ct);
		assertThat(padded[padded.length - 1]).isEqualTo((byte) 2);
		return new String(padded, 0, padded.length - 1, StandardCharsets.UTF_8);
	}

	private static byte[] toFixed32(java.math.BigInteger v) {
		byte[] b = v.toByteArray();
		byte[] out = new byte[32];
		System.arraycopy(b, Math.max(0, b.length - 32), out, Math.max(0, 32 - b.length), Math.min(32, b.length));
		return out;
	}

}
