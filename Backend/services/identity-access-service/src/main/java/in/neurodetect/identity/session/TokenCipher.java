package in.neurodetect.identity.session;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
final class TokenCipher {
	private static final byte[] AAD = "neurodetect-bff-session-v1".getBytes(StandardCharsets.UTF_8);
	private final SecretKeySpec key;
	private final SecureRandom random = new SecureRandom();

	TokenCipher(@Value("${neurodetect.bff-session.encryption-key}") String encodedKey) {
		byte[] bytes;
		try { bytes = Base64.getDecoder().decode(encodedKey); }
		catch (IllegalArgumentException ex) { throw new IllegalStateException("BFF_TOKEN_ENCRYPTION_KEY must be Base64", ex); }
		if (bytes.length != 32) throw new IllegalStateException("BFF_TOKEN_ENCRYPTION_KEY must decode to exactly 32 bytes");
		this.key = new SecretKeySpec(bytes, "AES");
	}

	String encrypt(String plaintext) {
		if (plaintext == null) return null;
		try {
			byte[] nonce = new byte[12]; random.nextBytes(nonce);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce)); cipher.updateAAD(AAD);
			byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
			byte[] value = new byte[nonce.length + ciphertext.length];
			System.arraycopy(nonce, 0, value, 0, nonce.length); System.arraycopy(ciphertext, 0, value, nonce.length, ciphertext.length);
			return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
		} catch (GeneralSecurityException ex) { throw new IllegalStateException("Token encryption failed", ex); }
	}

	String decrypt(String encoded) {
		if (encoded == null) return null;
		try {
			byte[] value = Base64.getUrlDecoder().decode(encoded);
			if (value.length < 29) throw new GeneralSecurityException("Ciphertext too short");
			byte[] nonce = java.util.Arrays.copyOfRange(value, 0, 12);
			byte[] ciphertext = java.util.Arrays.copyOfRange(value, 12, value.length);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, nonce)); cipher.updateAAD(AAD);
			return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
		} catch (GeneralSecurityException | IllegalArgumentException ex) { throw new IllegalStateException("Stored token cannot be decrypted", ex); }
	}
}
