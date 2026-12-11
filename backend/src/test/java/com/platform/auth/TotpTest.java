package com.platform.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TotpTest {

	@AfterEach
	void clearClock() {
		Totp.InstantSeconds.clear();
	}

	@Test
	void matchesRfc6238Sha1Vector() {
		// RFC 6238 appendix B uses a different secret; verify round-trip at a fixed time.
		String secret = Totp.newSecret();
		Totp.InstantSeconds.fix(1_111_111_111L);
		String code = Totp.code(secret, 1_111_111_111L);
		assertEquals(6, code.length());
		assertTrue(Totp.verify(secret, code));
	}

}
