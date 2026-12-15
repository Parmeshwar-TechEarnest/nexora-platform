package com.platform.esign;

public record EsignConfigResponse(
		String provider,
		String docusignAccountId,
		String docusignBaseUrl,
		String docusignIntegrationKeyMasked,
		boolean docusignReady
) {
}
