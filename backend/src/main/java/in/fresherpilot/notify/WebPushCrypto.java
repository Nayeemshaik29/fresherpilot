package in.fresherpilot.notify;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Web Push message encryption (RFC 8291, "aes128gcm" content coding from RFC 8188) and VAPID (RFC 8292) JWTs, using
 * only the JDK: ECDH P-256, HKDF-SHA256 (via HMAC), AES-128-GCM and ES256.
 */
final class WebPushCrypto {

	static final int RECORD_SIZE = 4096;

	private static final SecureRandom RANDOM = new SecureRandom();

	private static final Base64.Encoder B64URL = Base64.getUrlEncoder().withoutPadding();

	private static final ECParameterSpec P256 = p256();

	private WebPushCrypto() {
	}

	// ---------------------------------------------------------------- encryption (RFC 8291)

	static byte[] encrypt(byte[] payload, byte[] uaPublic, byte[] authSecret) {
		return encrypt(payload, uaPublic, authSecret, newKeyPair(), randomBytes(16));
	}

	/** Deterministic variant for tests (fixed server key pair and salt). */
	static byte[] encrypt(byte[] payload, byte[] uaPublic, byte[] authSecret, KeyPair asKeys, byte[] salt) {
		try {
			byte[] asPublic = encodePublic((ECPublicKey) asKeys.getPublic());
			KeyAgreement ka = KeyAgreement.getInstance("ECDH");
			ka.init(asKeys.getPrivate());
			ka.doPhase(decodePublic(uaPublic), true);
			byte[] ecdhSecret = ka.generateSecret();

			// IKM = HKDF(auth_secret, ecdh_secret, "WebPush: info\0" || ua_public || as_public, 32)
			byte[] prkKey = hmac(authSecret, ecdhSecret);
			byte[] keyInfo = concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublic, asPublic, new byte[] { 1 });
			byte[] ikm = hmac(prkKey, keyInfo);

			byte[] prk = hmac(salt, ikm);
			byte[] cek = Arrays.copyOf(hmac(prk, concat("Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), new byte[] { 1 })), 16);
			byte[] nonce = Arrays.copyOf(hmac(prk, concat("Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), new byte[] { 1 })), 12);

			Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
			c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
			byte[] ciphertext = c.doFinal(concat(payload, new byte[] { 2 })); // 0x02 = last (only) record

			ByteBuffer header = ByteBuffer.allocate(16 + 4 + 1 + asPublic.length);
			header.put(salt).putInt(RECORD_SIZE).put((byte) asPublic.length).put(asPublic);
			return concat(header.array(), ciphertext);
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException("Web Push encryption failed", e);
		}
	}

	// ---------------------------------------------------------------- VAPID (RFC 8292)

	/** {@code vapid t=<jwt>, k=<public key>} for the Authorization header. */
	static String vapidAuthorization(String audience, String subject, long expEpochSeconds, PrivateKey vapidPrivate,
			String vapidPublicB64) {
		try {
			String header = B64URL.encodeToString("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
			String claims = B64URL.encodeToString(("{\"aud\":\"" + audience + "\",\"exp\":" + expEpochSeconds + ",\"sub\":\""
					+ subject.replace("\"", "") + "\"}").getBytes(StandardCharsets.UTF_8));
			String signingInput = header + "." + claims;
			Signature s = Signature.getInstance("SHA256withECDSAinP1363Format");
			s.initSign(vapidPrivate);
			s.update(signingInput.getBytes(StandardCharsets.US_ASCII));
			return "vapid t=" + signingInput + "." + B64URL.encodeToString(s.sign()) + ", k=" + vapidPublicB64;
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException("VAPID signing failed", e);
		}
	}

	// ---------------------------------------------------------------- keys

	static KeyPair newKeyPair() {
		try {
			KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
			g.initialize(new ECGenParameterSpec("secp256r1"));
			return g.generateKeyPair();
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	/** 65-byte uncompressed point (0x04 || X || Y). */
	static byte[] encodePublic(ECPublicKey key) {
		ECPoint w = key.getW();
		return concat(new byte[] { 4 }, fixed32(w.getAffineX()), fixed32(w.getAffineY()));
	}

	static ECPublicKey decodePublic(byte[] raw) throws GeneralSecurityException {
		if (raw.length != 65 || raw[0] != 4) {
			throw new GeneralSecurityException("Expected a 65-byte uncompressed P-256 public key");
		}
		ECPoint point = new ECPoint(new BigInteger(1, Arrays.copyOfRange(raw, 1, 33)), new BigInteger(1, Arrays.copyOfRange(raw, 33, 65)));
		return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, P256));
	}

	/** Raw 32-byte private scalar, base64url (the format `npx web-push generate-vapid-keys` prints). */
	static PrivateKey decodePrivate(byte[] d) throws GeneralSecurityException {
		return KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, d), P256));
	}

	static byte[] hmac(byte[] key, byte[] data) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(key, "HmacSHA256"));
			return mac.doFinal(data);
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	static byte[] concat(byte[]... parts) {
		int len = 0;
		for (byte[] p : parts) {
			len += p.length;
		}
		ByteBuffer b = ByteBuffer.allocate(len);
		for (byte[] p : parts) {
			b.put(p);
		}
		return b.array();
	}

	private static byte[] fixed32(BigInteger v) {
		byte[] b = v.toByteArray();
		if (b.length == 32) {
			return b;
		}
		byte[] out = new byte[32];
		if (b.length > 32) {
			System.arraycopy(b, b.length - 32, out, 0, 32);
		}
		else {
			System.arraycopy(b, 0, out, 32 - b.length, b.length);
		}
		return out;
	}

	private static byte[] randomBytes(int n) {
		byte[] b = new byte[n];
		RANDOM.nextBytes(b);
		return b;
	}

	private static ECParameterSpec p256() {
		return ((ECPublicKey) newKeyPair().getPublic()).getParams();
	}

}
