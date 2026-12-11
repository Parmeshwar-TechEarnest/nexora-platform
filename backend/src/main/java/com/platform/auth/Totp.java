package com.platform.auth;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;

public final class Totp {

	private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
	private static final SecureRandom RANDOM = new SecureRandom();
	private static final int PERIOD_SECONDS = 30;
	private static final int WINDOW = 1;

	private Totp() {
	}

	public static String newSecret() {
		byte[] bytes = new byte[20];
		RANDOM.nextBytes(bytes);
		return encodeBase32(bytes);
	}

	public static String otpAuthUri(String issuer, String account, String secret) {
		String label = URLEncoder.encode(issuer + ":" + account, StandardCharsets.UTF_8).replace("+", "%20");
		String issuerParam = URLEncoder.encode(issuer, StandardCharsets.UTF_8).replace("+", "%20");
		return "otpauth://totp/" + label + "?secret=" + secret + "&issuer=" + issuerParam + "&digits=6&period=30";
	}

	public static String code(String secret) {
		return code(secret, InstantSeconds.now());
	}

	public static String code(String secret, long epochSeconds) {
		long counter = epochSeconds / PERIOD_SECONDS;
		return formatCode(hotp(decodeBase32(secret), counter));
	}

	public static boolean verify(String secret, String submitted) {
		if (secret == null || secret.isBlank() || submitted == null) {
			return false;
		}
		String code = submitted.trim();
		if (!code.matches("\\d{6}")) {
			return false;
		}
		long now = InstantSeconds.now();
		for (int offset = -WINDOW; offset <= WINDOW; offset++) {
			long counter = (now / PERIOD_SECONDS) + offset;
			if (formatCode(hotp(decodeBase32(secret), counter)).equals(code)) {
				return true;
			}
		}
		return false;
	}

	private static int hotp(byte[] key, long counter) {
		try {
			byte[] data = ByteBuffer.allocate(8).putLong(counter).array();
			Mac mac = Mac.getInstance("HmacSHA1");
			mac.init(new SecretKeySpec(key, "HmacSHA1"));
			byte[] hash = mac.doFinal(data);
			int offset = hash[hash.length - 1] & 0x0F;
			int binary = ((hash[offset] & 0x7F) << 24)
					| ((hash[offset + 1] & 0xFF) << 16)
					| ((hash[offset + 2] & 0xFF) << 8)
					| (hash[offset + 3] & 0xFF);
			return binary % 1_000_000;
		} catch (Exception exception) {
			throw new IllegalStateException("Unable to generate TOTP", exception);
		}
	}

	private static String formatCode(int value) {
		return String.format(Locale.ROOT, "%06d", value);
	}

	private static String encodeBase32(byte[] data) {
		StringBuilder out = new StringBuilder((data.length * 8 + 4) / 5);
		int buffer = 0;
		int bitsLeft = 0;
		for (byte value : data) {
			buffer = (buffer << 8) | (value & 0xFF);
			bitsLeft += 8;
			while (bitsLeft >= 5) {
				out.append(ALPHABET.charAt((buffer >> (bitsLeft - 5)) & 31));
				bitsLeft -= 5;
			}
		}
		if (bitsLeft > 0) {
			out.append(ALPHABET.charAt((buffer << (5 - bitsLeft)) & 31));
		}
		return out.toString();
	}

	private static byte[] decodeBase32(String secret) {
		String cleaned = secret.trim().toUpperCase(Locale.ROOT).replace("=", "").replace(" ", "");
		int buffer = 0;
		int bitsLeft = 0;
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		for (int i = 0; i < cleaned.length(); i++) {
			int value = ALPHABET.indexOf(cleaned.charAt(i));
			if (value < 0) {
				throw new IllegalArgumentException("Invalid authenticator secret");
			}
			buffer = (buffer << 5) | value;
			bitsLeft += 5;
			if (bitsLeft >= 8) {
				out.write((buffer >> (bitsLeft - 8)) & 0xFF);
				bitsLeft -= 8;
			}
		}
		return out.toByteArray();
	}

	static final class InstantSeconds {
		private static Long fixed;

		private InstantSeconds() {
		}

		static long now() {
			return fixed == null ? System.currentTimeMillis() / 1000L : fixed;
		}

		static void fix(long epochSeconds) {
			fixed = epochSeconds;
		}

		static void clear() {
			fixed = null;
		}
	}

}
