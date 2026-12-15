package com.platform.esign;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
public class StubEsignProvider implements EsignProvider {

	@Override
	public String code() {
		return "Stub";
	}

	@Override
	public EsignDispatch send(
			UUID instanceId,
			String letterNumber,
			String subject,
			String body,
			String signerEmail,
			String signerName
	) {
		String envelopeId = "stub-" + UUID.randomUUID();
		return new EsignDispatch(new EsignEnvelope(envelopeId, code()), Map.of());
	}

}
