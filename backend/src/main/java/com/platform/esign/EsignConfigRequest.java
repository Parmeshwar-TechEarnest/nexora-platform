package com.platform.esign;

public record EsignConfigRequest(
		String provider,
		String docusignAccountId,
		String docusignBaseUrl,
		String docusignIntegrationKey
) {
}
