package com.platform.esign;

import java.util.UUID;

public interface EsignProvider {

	String code();

	EsignDispatch send(
			UUID instanceId,
			String letterNumber,
			String subject,
			String body,
			String signerEmail,
			String signerName
	);

}
