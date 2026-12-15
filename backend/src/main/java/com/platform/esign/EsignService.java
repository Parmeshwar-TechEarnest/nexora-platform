package com.platform.esign;

import com.platform.applications.ModuleAccess;
import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.properties.PropertyService;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import com.platform.records.SaveRecordRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class EsignService {

	private final ModuleAccess moduleAccess;
	private final DataTableRepository tableRepository;
	private final RecordService recordService;
	private final CatalogService catalogService;
	private final PlatformUserRepository userRepository;
	private final PropertyService propertyService;
	private final StubEsignProvider stubProvider;
	private final DocuSignEsignProvider docuSignProvider;

	public EsignService(
			ModuleAccess moduleAccess,
			DataTableRepository tableRepository,
			RecordService recordService,
			CatalogService catalogService,
			PlatformUserRepository userRepository,
			PropertyService propertyService,
			StubEsignProvider stubProvider,
			DocuSignEsignProvider docuSignProvider
	) {
		this.moduleAccess = moduleAccess;
		this.tableRepository = tableRepository;
		this.recordService = recordService;
		this.catalogService = catalogService;
		this.userRepository = userRepository;
		this.propertyService = propertyService;
		this.stubProvider = stubProvider;
		this.docuSignProvider = docuSignProvider;
	}

	@Transactional(readOnly = true)
	public EsignConfigResponse config(PlatformPrincipal principal) {
		requireAdmin(principal);
		ensureProperties(principal.getInstanceId());
		return readConfig(principal.getInstanceId());
	}

	@Transactional
	public EsignConfigResponse saveConfig(PlatformPrincipal principal, EsignConfigRequest request) {
		requireAdmin(principal);
		ensureProperties(principal.getInstanceId());
		UUID instanceId = principal.getInstanceId();
		String provider = normalizeProvider(request.provider());
		propertyService.apply(instanceId, PropertyService.ESIGN_PROVIDER, provider, "Active e-sign provider: Stub or DocuSign");
		if (request.docusignAccountId() != null) {
			propertyService.apply(
					instanceId,
					PropertyService.ESIGN_DOCUSIGN_ACCOUNT_ID,
					request.docusignAccountId().trim(),
					"DocuSign account id (adapter shell)"
			);
		}
		if (request.docusignBaseUrl() != null) {
			String base = request.docusignBaseUrl().trim();
			if (!base.isBlank()) {
				requireHttp(base);
			}
			propertyService.apply(
					instanceId,
					PropertyService.ESIGN_DOCUSIGN_BASE_URL,
					base.isBlank() ? "https://demo.docusign.net" : base,
					"DocuSign REST base URL"
			);
		}
		if (request.docusignIntegrationKey() != null && !request.docusignIntegrationKey().isBlank()) {
			propertyService.apply(
					instanceId,
					PropertyService.ESIGN_DOCUSIGN_INTEGRATION_KEY,
					request.docusignIntegrationKey().trim(),
					"DocuSign integration key (stored; OAuth not wired yet)"
			);
		}
		return readConfig(instanceId);
	}

	@Transactional
	public EsignSendResponse send(PlatformPrincipal principal, UUID letterId) {
		moduleAccess.require(principal, "HRSD");
		requireAgent(principal);
		ensureProperties(principal.getInstanceId());
		DataTable letters = requireLetters(principal.getInstanceId());
		ensureEsignFields(letters.getId());
		RecordResponse letter = recordService.get(principal, letters.getId(), letterId);
		String status = text(letter.values().get("issue_status"));
		if (!"Issued".equalsIgnoreCase(status) && !"Sent for signature".equalsIgnoreCase(status)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only an issued letter can be sent for signature");
		}
		if ("Signed".equalsIgnoreCase(status)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This letter is already signed");
		}
		String existingEnvelope = text(letter.values().get("envelope_id"));
		if (!existingEnvelope.isBlank() && "Sent for signature".equalsIgnoreCase(status)) {
			return new EsignSendResponse(
					letter.id(),
					status,
					text(letter.values().get("provider")),
					existingEnvelope,
					Map.of()
			);
		}
		Signer signer = signerOf(principal, letter);
		EsignProvider provider = resolveProvider(principal.getInstanceId());
		EsignDispatch dispatch = provider.send(
				principal.getInstanceId(),
				text(letter.values().get("number")),
				text(letter.values().get("subject")),
				text(letter.values().get("body")),
				signer.email(),
				signer.name()
		);
		Map<String, String> values = new HashMap<>(letter.values());
		values.put("issue_status", "Sent for signature");
		values.put("provider", dispatch.envelope().provider());
		values.put("envelope_id", dispatch.envelope().envelopeId());
		recordService.update(principal, letters.getId(), letter.id(), new SaveRecordRequest(values));
		return new EsignSendResponse(
				letter.id(),
				"Sent for signature",
				dispatch.envelope().provider(),
				dispatch.envelope().envelopeId(),
				dispatch.outbound() == null ? Map.of() : dispatch.outbound()
		);
	}

	@Transactional
	public EsignSendResponse callback(PlatformPrincipal principal, EsignCallbackRequest request) {
		moduleAccess.require(principal, "HRSD");
		requireAgent(principal);
		String envelopeId = request.envelopeId().trim();
		String wanted = request.status() == null || request.status().isBlank()
				? "Signed"
				: request.status().trim();
		if (!"Signed".equalsIgnoreCase(wanted)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Callback only accepts Signed");
		}
		DataTable letters = requireLetters(principal.getInstanceId());
		ensureEsignFields(letters.getId());
		RecordResponse letter = findByEnvelope(principal, letters.getId(), envelopeId);
		if (letter == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No letter matches that envelope");
		}
		Map<String, String> values = new HashMap<>(letter.values());
		values.put("issue_status", "Signed");
		values.put("envelope_id", envelopeId);
		if (text(values.get("provider")).isBlank()) {
			values.put("provider", resolveProvider(principal.getInstanceId()).code());
		}
		recordService.update(principal, letters.getId(), letter.id(), new SaveRecordRequest(values));
		return new EsignSendResponse(letter.id(), "Signed", text(values.get("provider")), envelopeId, Map.of());
	}

	private EsignConfigResponse readConfig(UUID instanceId) {
		String provider = normalizeProvider(propertyService.value(instanceId, PropertyService.ESIGN_PROVIDER, "Stub"));
		String accountId = propertyService.value(instanceId, PropertyService.ESIGN_DOCUSIGN_ACCOUNT_ID, "").trim();
		String baseUrl = propertyService.value(instanceId, PropertyService.ESIGN_DOCUSIGN_BASE_URL, "https://demo.docusign.net").trim();
		String key = propertyService.value(instanceId, PropertyService.ESIGN_DOCUSIGN_INTEGRATION_KEY, "").trim();
		boolean ready = !accountId.isBlank() && !key.isBlank();
		return new EsignConfigResponse(provider, accountId, baseUrl, mask(key), ready);
	}

	private void ensureProperties(UUID instanceId) {
		propertyService.applyIfAbsent(instanceId, PropertyService.ESIGN_PROVIDER, "Stub", "Active e-sign provider: Stub or DocuSign");
		propertyService.applyIfAbsent(instanceId, PropertyService.ESIGN_DOCUSIGN_ACCOUNT_ID, "", "DocuSign account id (adapter shell)");
		propertyService.applyIfAbsent(
				instanceId,
				PropertyService.ESIGN_DOCUSIGN_BASE_URL,
				"https://demo.docusign.net",
				"DocuSign REST base URL"
		);
		propertyService.applyIfAbsent(
				instanceId,
				PropertyService.ESIGN_DOCUSIGN_INTEGRATION_KEY,
				"",
				"DocuSign integration key (stored; OAuth not wired yet)"
		);
	}

	private EsignProvider resolveProvider(UUID instanceId) {
		String code = normalizeProvider(propertyService.value(instanceId, PropertyService.ESIGN_PROVIDER, "Stub"));
		if ("DocuSign".equals(code)) {
			return docuSignProvider;
		}
		return stubProvider;
	}

	private static String normalizeProvider(String raw) {
		if (raw == null || raw.isBlank()) {
			return "Stub";
		}
		String trimmed = raw.trim();
		if ("docusign".equalsIgnoreCase(trimmed)) {
			return "DocuSign";
		}
		if ("stub".equalsIgnoreCase(trimmed)) {
			return "Stub";
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provider must be Stub or DocuSign");
	}

	private static String mask(String key) {
		if (key == null || key.isBlank()) {
			return "";
		}
		if (key.length() <= 4) {
			return "****";
		}
		return "****" + key.substring(key.length() - 4);
	}

	private static void requireHttp(String value) {
		String lower = value.toLowerCase();
		if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "DocuSign base URL must start with http:// or https://");
		}
	}

	private void ensureEsignFields(UUID tableId) {
		catalogService.ensureFieldChoices(tableId, "issue_status", List.of(
				"Draft",
				"Pending approval",
				"Issued",
				"Sent for signature",
				"Signed"
		));
	}

	private RecordResponse findByEnvelope(PlatformPrincipal principal, UUID tableId, String envelopeId) {
		for (RecordResponse row : recordService.list(principal, tableId)) {
			if (envelopeId.equals(text(row.values().get("envelope_id")))) {
				return row;
			}
		}
		return null;
	}

	private Signer signerOf(PlatformPrincipal principal, RecordResponse letter) {
		String openedFor = text(letter.values().get("opened_for"));
		if (!openedFor.isBlank()) {
			try {
				PlatformUser person = userRepository.findById(UUID.fromString(openedFor))
						.filter(user -> user.getInstance().getId().equals(principal.getInstanceId()))
						.orElse(null);
				if (person != null) {
					String email = person.getEmail() == null || person.getEmail().isBlank()
							? person.getUsername() + "@example.test"
							: person.getEmail();
					return new Signer(email, person.getDisplayName());
				}
			} catch (IllegalArgumentException ignored) {
				// fall through
			}
		}
		return new Signer("signer@example.test", "Signer");
	}

	private DataTable requireLetters(UUID instanceId) {
		for (DataTable table : tableRepository.findForInstance(instanceId)) {
			if ("Generated document".equals(table.getLabel())
					&& table.getApplication() != null
					&& "HR Service Delivery".equals(table.getApplication().getName())) {
				List<FieldDefinition> fields = catalogService.fieldsOf(table);
				boolean hasEnvelope = fields.stream().anyMatch(field -> "envelope_id".equals(field.getName()));
				if (!hasEnvelope) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upgrade HR Service Delivery for e-sign fields");
				}
				return table;
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Install HR Service Delivery first");
	}

	private void requireAgent(PlatformPrincipal principal) {
		if (principal.getRoles() != null
				&& (principal.getRoles().contains("ADMIN") || principal.getRoles().contains("HR_AGENT"))) {
			return;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only HR staff can send letters for signature");
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (principal.getRoles() == null || !principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can manage e-sign config");
		}
	}

	private static String text(String value) {
		return value == null ? "" : value.trim();
	}

	private record Signer(String email, String name) {
	}

}
