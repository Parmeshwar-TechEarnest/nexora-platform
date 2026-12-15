package com.platform.esign;

import com.platform.properties.PropertyService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Named DocuSign adapter shell: builds the outbound envelope create shape from
 * instance config. Does not perform OAuth or call DocuSign HTTP yet.
 */
@Component
public class DocuSignEsignProvider implements EsignProvider {

	private final PropertyService properties;

	public DocuSignEsignProvider(PropertyService properties) {
		this.properties = properties;
	}

	@Override
	public String code() {
		return "DocuSign";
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
		String accountId = properties.value(instanceId, PropertyService.ESIGN_DOCUSIGN_ACCOUNT_ID, "").trim();
		String baseUrl = properties.value(instanceId, PropertyService.ESIGN_DOCUSIGN_BASE_URL, "https://demo.docusign.net").trim();
		String integrationKey = properties.value(instanceId, PropertyService.ESIGN_DOCUSIGN_INTEGRATION_KEY, "").trim();
		if (accountId.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set esign.docusign.account.id before using DocuSign");
		}
		if (integrationKey.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set esign.docusign.integration.key before using DocuSign");
		}
		if (baseUrl.isBlank()) {
			baseUrl = "https://demo.docusign.net";
		}

		String documentName = (letterNumber == null || letterNumber.isBlank() ? "letter" : letterNumber) + ".html";
		String html = body == null || body.isBlank()
				? "<html><body><p>" + escape(subject) + "</p></body></html>"
				: body;
		String documentBase64 = Base64.getEncoder().encodeToString(html.getBytes(StandardCharsets.UTF_8));

		Map<String, Object> document = new LinkedHashMap<>();
		document.put("documentBase64", documentBase64);
		document.put("name", documentName);
		document.put("fileExtension", "html");
		document.put("documentId", "1");

		Map<String, Object> signer = new LinkedHashMap<>();
		signer.put("email", signerEmail);
		signer.put("name", signerName);
		signer.put("recipientId", "1");
		signer.put("routingOrder", "1");

		Map<String, Object> recipients = new LinkedHashMap<>();
		recipients.put("signers", List.of(signer));

		Map<String, Object> envelopeDefinition = new LinkedHashMap<>();
		envelopeDefinition.put("emailSubject", subject == null || subject.isBlank() ? "Please sign" : subject);
		envelopeDefinition.put("documents", List.of(document));
		envelopeDefinition.put("recipients", recipients);
		envelopeDefinition.put("status", "sent");

		Map<String, Object> outbound = new LinkedHashMap<>();
		outbound.put("provider", code());
		outbound.put("baseUrl", baseUrl);
		outbound.put("accountId", accountId);
		outbound.put("path", "/restapi/v2.1/accounts/" + accountId + "/envelopes");
		outbound.put("method", "POST");
		outbound.put("oauth", "not_configured");
		outbound.put("envelopeDefinition", envelopeDefinition);

		String envelopeId = "docusign-" + UUID.randomUUID();
		return new EsignDispatch(new EsignEnvelope(envelopeId, code()), outbound);
	}

	private static String escape(String value) {
		if (value == null) {
			return "";
		}
		return value
				.replace("&", "&amp;")
				.replace("<", "&lt;")
				.replace(">", "&gt;")
				.replace("\"", "&quot;");
	}

}
