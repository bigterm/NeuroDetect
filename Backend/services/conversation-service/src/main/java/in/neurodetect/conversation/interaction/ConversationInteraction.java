package in.neurodetect.conversation.interaction;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "conversation_interactions")
public class ConversationInteraction {

	@Id
	private UUID id;

	@Column(name = "conversation_id", nullable = false)
	private UUID conversationId;

	@Column(name = "client_request_id", nullable = false, length = 128)
	private String clientRequestId;

	@Enumerated(EnumType.STRING)
	@Column(name = "operation_type", nullable = false, length = 30)
	private InteractionOperation operationType;

	@Column(name = "request_fingerprint", nullable = false, length = 64, columnDefinition = "char(64)")
	@JdbcTypeCode(SqlTypes.CHAR)
	private String requestFingerprint;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private InteractionStatus status;

	@Column(name = "upstream_idempotency_key", length = 128)
	private String upstreamIdempotencyKey;

	@Column(name = "upstream_assessment_reference")
	private UUID upstreamAssessmentReference;

	@Column(name = "upstream_request_payload", columnDefinition = "text")
	private String upstreamRequestPayload;

	@Column(name = "response_payload", columnDefinition = "text")
	private String responsePayload;

	@Column(name = "failure_code", length = 80)
	private String failureCode;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected ConversationInteraction() {
	}

	public static ConversationInteraction create(
			UUID conversationId,
			String clientRequestId,
			InteractionOperation operation,
			String fingerprint,
			Instant now) {
		ConversationInteraction interaction = new ConversationInteraction();
		interaction.id = UUID.randomUUID();
		interaction.conversationId = conversationId;
		interaction.clientRequestId = clientRequestId;
		interaction.operationType = operation;
		interaction.requestFingerprint = fingerprint;
		interaction.status = InteractionStatus.PROCESSING;
		interaction.upstreamIdempotencyKey = "conversation-" + interaction.id;
		interaction.createdAt = now;
		interaction.updatedAt = now;
		return interaction;
	}

	public void prepareUpstream(UUID assessmentId, String requestPayload, Instant now) {
		this.upstreamAssessmentReference = assessmentId;
		this.upstreamRequestPayload = requestPayload;
		this.status = InteractionStatus.PROCESSING;
		this.failureCode = null;
		this.updatedAt = now;
	}

	public void recordAssessmentApplied(UUID assessmentId, Instant now) {
		this.upstreamAssessmentReference = assessmentId;
		this.status = InteractionStatus.APPLIED_TO_ASSESSMENT;
		this.failureCode = null;
		this.updatedAt = now;
	}

	public void complete(String responsePayload, Instant now) {
		this.responsePayload = responsePayload;
		this.status = InteractionStatus.COMPLETED;
		this.failureCode = null;
		this.updatedAt = now;
	}

	public void retryableFailure(String code, Instant now) {
		this.status = InteractionStatus.RETRYABLE_FAILURE;
		this.failureCode = code;
		this.updatedAt = now;
	}

	public void terminalFailure(String code, Instant now) {
		this.status = InteractionStatus.TERMINAL_FAILURE;
		this.failureCode = code;
		this.updatedAt = now;
	}

	public void retry(Instant now) {
		this.status = InteractionStatus.PROCESSING;
		this.updatedAt = now;
	}

	public UUID getId() { return id; }
	public UUID getConversationId() { return conversationId; }
	public String getClientRequestId() { return clientRequestId; }
	public InteractionOperation getOperationType() { return operationType; }
	public String getRequestFingerprint() { return requestFingerprint; }
	public InteractionStatus getStatus() { return status; }
	public String getUpstreamIdempotencyKey() { return upstreamIdempotencyKey; }
	public UUID getUpstreamAssessmentReference() { return upstreamAssessmentReference; }
	public String getUpstreamRequestPayload() { return upstreamRequestPayload; }
	public String getResponsePayload() { return responsePayload; }
	public String getFailureCode() { return failureCode; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
}
