package com.platform.auth;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

public final class SignOnProofs {

	private static final SecureRandom RANDOM = new SecureRandom();

	private SignOnProofs() {
	}

	public static String newSecret() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return HexFormat.of().formatHex(bytes);
	}

	public static String sign(String secret, String instance, String username, long expires) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			byte[] raw = mac.doFinal(payload(instance, username, expires).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(raw);
		} catch (Exception exception) {
			throw new IllegalStateException("Unable to sign the return", exception);
		}
	}

	public static boolean matches(String secret, String instance, String username, long expires, String proof) {
		if (secret == null || secret.isBlank() || proof == null || proof.isBlank()) {
			return false;
		}
		byte[] expected = sign(secret, instance, username, expires).getBytes(StandardCharsets.UTF_8);
		byte[] given = proof.getBytes(StandardCharsets.UTF_8);
		return MessageDigest.isEqual(expected, given);
	}

	private static String payload(String instance, String username, long expires) {
		return instance + "\n" + username + "\n" + expires;
	}

}
