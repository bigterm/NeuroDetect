package in.neurodetect.conversation.message;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "chat_messages")
public class ChatMessage {

	@Id
	private UUID id;

	@Column(name = "conversation_id", nullable = false)
	private UUID conversationId;

	@Column(name = "sequence_number", nullable = false)
	private long sequenceNumber;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MessageRole role;

	@Enumerated(EnumType.STRING)
	@Column(name = "message_type", nullable = false, length = 30)
	private MessageType messageType;

	@Column(name = "text_content", nullable = false, columnDefinition = "text")
	private String textContent;

	@Column(nullable = false, length = 12)
	private String language;

	@Column(name = "question_id", length = 100)
	private String questionId;

	@Column(name = "questionnaire_code", length = 100)
	private String questionnaireCode;

	@Column(name = "questionnaire_version")
	private Integer questionnaireVersion;

	@Column(name = "interaction_id")
	private UUID interactionId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected ChatMessage() {
	}

	public static ChatMessage create(
			UUID conversationId,
			long sequenceNumber,
			MessageRole role,
			MessageType type,
			String text,
			String language,
			String questionId,
			String questionnaireCode,
			Integer questionnaireVersion,
			UUID interactionId,
			Instant now) {
		ChatMessage message = new ChatMessage();
		message.id = UUID.randomUUID();
		message.conversationId = conversationId;
		message.sequenceNumber = sequenceNumber;
		message.role = role;
		message.messageType = type;
		message.textContent = text;
		message.language = language;
		message.questionId = questionId;
		message.questionnaireCode = questionnaireCode;
		message.questionnaireVersion = questionnaireVersion;
		message.interactionId = interactionId;
		message.createdAt = now;
		return message;
	}

	public UUID getId() { return id; }
	public UUID getConversationId() { return conversationId; }
	public long getSequenceNumber() { return sequenceNumber; }
	public MessageRole getRole() { return role; }
	public MessageType getMessageType() { return messageType; }
	public String getTextContent() { return textContent; }
	public String getLanguage() { return language; }
	public String getQuestionId() { return questionId; }
	public String getQuestionnaireCode() { return questionnaireCode; }
	public Integer getQuestionnaireVersion() { return questionnaireVersion; }
	public UUID getInteractionId() { return interactionId; }
	public Instant getCreatedAt() { return createdAt; }
}
