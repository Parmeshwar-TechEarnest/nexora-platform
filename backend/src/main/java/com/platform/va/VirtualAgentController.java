package com.platform.va;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.VaConversation;
import com.platform.domain.VaConversationRepository;
import com.platform.domain.VaMessage;
import com.platform.domain.VaMessageRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/va")
public class VirtualAgentController {

	private final VaConversationRepository conversations;
	private final VaMessageRepository messages;

	public VirtualAgentController(VaConversationRepository conversations, VaMessageRepository messages) {
		this.conversations = conversations;
		this.messages = messages;
	}

	@GetMapping("/conversations")
	public List<VaConversation> listConversations(Authentication authentication) {
		PlatformPrincipal principal = principal(authentication);
		return conversations.findByInstanceIdAndUserIdOrderByUpdatedAtDesc(principal.getInstanceId(), principal.getUserId());
	}

	@GetMapping("/conversations/{id}/messages")
	public List<VaMessage> listMessages(Authentication authentication, @PathVariable UUID id) {
		PlatformPrincipal principal = principal(authentication);
		conversations.findByIdAndInstanceId(id, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
		return messages.findByConversationIdOrderByCreatedAtAsc(id);
	}

	@PostMapping("/chat")
	public ChatResponse chat(Authentication authentication, @Valid @RequestBody ChatRequest request) {
		PlatformPrincipal principal = principal(authentication);
		Instant now = Instant.now();

		VaConversation conv = request.conversationId() != null
				? conversations.findByIdAndInstanceId(request.conversationId(), principal.getInstanceId()).orElse(null)
				: null;
		if (conv == null) {
			conv = new VaConversation();
			conv.setId(UUID.randomUUID());
			conv.setInstanceId(principal.getInstanceId());
			conv.setUserId(principal.getUserId());
			conv.setTopic(detectTopic(request.message()));
			conv.setStatus("OPEN");
			conv.setCreatedAt(now);
			conv.setUpdatedAt(now);
			conversations.save(conv);
		}

		VaMessage userMsg = new VaMessage();
		userMsg.setId(UUID.randomUUID());
		userMsg.setConversationId(conv.getId());
		userMsg.setSender("USER");
		userMsg.setMessage(request.message().trim());
		userMsg.setCreatedAt(now);
		messages.save(userMsg);

		String reply = buildReply(request.message());
		VaMessage agentMsg = new VaMessage();
		agentMsg.setId(UUID.randomUUID());
		agentMsg.setConversationId(conv.getId());
		agentMsg.setSender("AGENT");
		agentMsg.setMessage(reply);
		agentMsg.setCreatedAt(now.plusMillis(1));
		messages.save(agentMsg);

		conv.setUpdatedAt(now);
		conversations.save(conv);

		return new ChatResponse(conv.getId(), conv.getTopic(), reply);
	}

	private String detectTopic(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		if (lower.contains("password") || lower.contains("reset")) return "password_reset";
		if (lower.contains("laptop") || lower.contains("request") || lower.contains("catalog")) return "catalog_request";
		if (lower.contains("knowledge") || lower.contains("policy") || lower.contains("article")) return "knowledge_search";
		if (lower.contains("incident") || lower.contains("issue") || lower.contains("broken")) return "incident_triage";
		return "general";
	}

	private String buildReply(String text) {
		String topic = detectTopic(text);
		return switch (topic) {
			case "password_reset" -> "You can reset your password from Account > Password (/password), or I can route this to IT Support.";
			case "catalog_request" -> "You can browse and submit hardware/software requests in the Service Catalog (/catalog).";
			case "knowledge_search" -> "Check the Knowledge Base (/portal or /knowledge-studio) for published policies and how-to articles.";
			case "incident_triage" -> "I can help log an Incident—open Tables > Incident (/tables) or describe the impact and urgency here.";
			default -> "Hi! I'm the NEXORA Virtual Agent. Ask me about password resets, catalog requests, knowledge articles, or logging an incident.";
		};
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

	public record ChatRequest(UUID conversationId, @NotBlank String message) {}
	public record ChatResponse(UUID conversationId, String topic, String reply) {}
}
