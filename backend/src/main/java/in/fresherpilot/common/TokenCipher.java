package in.fresherpilot.common;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * AES-256-GCM for OAuth refresh tokens at rest. Output: {@code v1:base64(iv[12] || ciphertext+tag)}. A fresh random
 * IV per encryption; GCM's tag makes any tampering fail decryption. The key comes only from TOKEN_ENCRYPTION_KEY.
 */
@Component
public class TokenCipher {

	private static final String PREFIX = "v1:";

	private static final int IV_BYTES = 12;

	private static final int TAG_BITS = 128;

	private final SecretKey key;

	private final SecureRandom random = new SecureRandom();

	public TokenCipher(@Value("${app.security.token-encryption-key:}") String base64Key) {
		if (base64Key == null || base64Key.isBlank()) {
			this.key = null;
			return;
		}
		byte[] bytes = Base64.getDecoder().decode(base64Key.trim());
		if (bytes.length != 32) {
			throw new IllegalStateException("TOKEN_ENCRYPTION_KEY must be 32 bytes, base64. Use: openssl rand -base64 32");
		}
		this.key = new SecretKeySpec(bytes, "AES");
	}

	/** False when no key is configured: features that store tokens (Gmail) are then disabled. */
	public boolean available() {
		return key != null;
	}

	public String encrypt(String plaintext) {
		requireKey();
		try {
			byte[] iv = new byte[IV_BYTES];
			random.nextBytes(iv);
			Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
			c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
			byte[] ct = c.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
			return PREFIX + Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + ct.length).put(iv).put(ct).array());
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException("Encryption failed", e);
		}
	}

	public String decrypt(String stored) {
		requireKey();
		if (stored == null || !stored.startsWith(PREFIX)) {
			throw new IllegalArgumentException("Unknown token format");
		}
		try {
			byte[] all = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
			Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
			c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
			return new String(c.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException("Token could not be decrypted (wrong key or tampered data)", e);
		}
	}

	private void requireKey() {
		if (key == null) {
			throw new IllegalStateException("TOKEN_ENCRYPTION_KEY is not set");
		}
	}

}
