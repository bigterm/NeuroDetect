package in.neurodetect.conversation.transcription;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import in.neurodetect.conversation.conversation.ConversationStatus;
import in.neurodetect.conversation.conversation.ConversationStore;
import in.neurodetect.conversation.conversation.ConversationStore.ConversationSnapshot;
import in.neurodetect.conversation.exception.ApiException;
import in.neurodetect.conversation.transcription.SttModels.SttRequest;
import in.neurodetect.conversation.transcription.SttModels.SttResponse;
import in.neurodetect.conversation.transcription.TranscriptionApiModels.Transcript;
import in.neurodetect.conversation.transcription.TranscriptionApiModels.TranscriptionResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class TranscriptionService {

	private static final Set<String> ALLOWED_MEDIA_TYPES = Set.of(
			"audio/webm",
			"audio/mp4",
			"audio/x-m4a",
			"audio/mpeg",
			"audio/ogg",
			"audio/wav",
			"audio/x-wav");
	private static final Set<String> ALLOWED_LANGUAGE_HINTS = Set.of("auto", "en", "hi", "hi-Latn");
	private static final Pattern REQUEST_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}");

	private final ConversationStore store;
	private final SttClient sttClient;
	private final boolean enabled;
	private final long maxUploadBytes;

	public TranscriptionService(
			ConversationStore store,
			SttClient sttClient,
			@Value("${stt.enabled:true}") boolean enabled,
			@Value("${stt.max-upload-bytes:10485760}") long maxUploadBytes) {
		this.store = store;
		this.sttClient = sttClient;
		this.enabled = enabled;
		this.maxUploadBytes = maxUploadBytes;
	}

	public TranscriptionResponse transcribe(
			UUID conversationId,
			MultipartFile audio,
			String clientRequestId,
			String languageHint) {
		if (!enabled) {
			throw error(
					"STT_SERVICE_UNAVAILABLE",
					"Voice transcription is disabled. You can continue by typing your answer.",
					HttpStatus.SERVICE_UNAVAILABLE);
		}
		ConversationSnapshot conversation = store.get(conversationId);
		if (conversation.status() != ConversationStatus.ACTIVE
				|| !"IN_PROGRESS".equals(conversation.assessmentStatus())) {
			throw error(
					"CONVERSATION_NOT_ACTIVE",
					"Voice input is available only for an active questionnaire question.",
					HttpStatus.CONFLICT);
		}
		if (conversation.activeInteractionId() != null || store.getActiveCandidate(conversationId) != null) {
			throw error(
					"CONVERSATION_NOT_ACTIVE",
					"Finish the current pending action before recording another response.",
					HttpStatus.CONFLICT);
		}
		String requestId = clientRequestId == null ? "" : clientRequestId.trim();
		if (!REQUEST_ID.matcher(requestId).matches()) {
			throw error(
					"INVALID_TRANSCRIPTION_REQUEST",
					"The transcription request reference is invalid.",
					HttpStatus.BAD_REQUEST);
		}
		if (!ALLOWED_LANGUAGE_HINTS.contains(languageHint)) {
			throw error(
					"INVALID_TRANSCRIPTION_REQUEST",
					"The language hint must be auto, en, hi or hi-Latn.",
					HttpStatus.BAD_REQUEST);
		}
		if (audio == null || audio.isEmpty()) {
			throw error("EMPTY_AUDIO", "The recording is empty.", HttpStatus.BAD_REQUEST);
		}
		if (audio.getSize() > maxUploadBytes) {
			throw error(
					"AUDIO_TOO_LARGE",
					"The recording exceeds the configured upload limit.",
					HttpStatus.PAYLOAD_TOO_LARGE);
		}
		String mediaType = normalizeMediaType(audio.getContentType());
		if (!ALLOWED_MEDIA_TYPES.contains(mediaType)) {
			throw error(
					"INVALID_AUDIO_FORMAT",
					"The browser supplied an unsupported audio media type.",
					HttpStatus.UNSUPPORTED_MEDIA_TYPE);
		}

		SttResponse result = sttClient.transcribe(new SttRequest(
				read(audio),
				filename(mediaType),
				mediaType,
				requestId,
				languageHint));
		validate(result, requestId);
		return new TranscriptionResponse(
				conversationId,
				result.transcriptionRequestId(),
				result.status(),
				new Transcript(result.text().trim(), result.detectedLanguage(), true),
				result.requestedLanguage(),
				result.model(),
				result.durationSeconds(),
				result.inferenceSeconds(),
				result.processingSeconds(),
				true,
				result.warnings() == null ? List.of() : List.copyOf(result.warnings()));
	}

	private void validate(SttResponse result, String requestId) {
		if (result == null
				|| !requestId.equals(result.transcriptionRequestId())
				|| !"TRANSCRIBED".equals(result.status())
				|| result.text() == null
				|| result.text().isBlank()
				|| result.model() == null
				|| result.model().isBlank()
				|| result.requestedLanguage() == null
				|| result.durationSeconds() == null
				|| result.inferenceSeconds() == null
				|| result.processingSeconds() == null
				|| !Boolean.TRUE.equals(result.requiresUserConfirmation())) {
			throw error(
					"INVALID_STT_RESPONSE",
					"The local speech recognition service returned incomplete data.",
					HttpStatus.BAD_GATEWAY);
		}
	}

	private byte[] read(MultipartFile audio) {
		try {
			return audio.getBytes();
		}
		catch (IOException exception) {
			throw new SttClientException(
					"AUDIO_DECODE_FAILED",
					"The uploaded recording could not be read.",
					HttpStatus.UNPROCESSABLE_ENTITY,
					exception);
		}
	}

	private String normalizeMediaType(String contentType) {
		if (contentType == null) {
			return "";
		}
		int parameters = contentType.indexOf(';');
		return (parameters >= 0 ? contentType.substring(0, parameters) : contentType)
				.trim()
				.toLowerCase();
	}

	private String filename(String mediaType) {
		return switch (mediaType) {
			case "audio/webm" -> "recording.webm";
			case "audio/mp4", "audio/x-m4a" -> "recording.mp4";
			case "audio/mpeg" -> "recording.mp3";
			case "audio/ogg" -> "recording.ogg";
			default -> "recording.wav";
		};
	}

	private ApiException error(String code, String message, HttpStatus status) {
		return new ApiException(code, message, status);
	}
}

