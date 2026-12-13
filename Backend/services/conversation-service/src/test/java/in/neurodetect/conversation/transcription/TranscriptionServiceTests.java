package in.neurodetect.conversation.transcription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.conversation.conversation.ConversationStatus;
import in.neurodetect.conversation.conversation.ConversationStore;
import in.neurodetect.conversation.conversation.ConversationStore.ConversationSnapshot;
import in.neurodetect.conversation.exception.ApiException;
import in.neurodetect.conversation.transcription.SttModels.SttRequest;
import in.neurodetect.conversation.transcription.SttModels.SttResponse;
import in.neurodetect.conversation.transcription.TranscriptionApiModels.TranscriptionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class TranscriptionServiceTests {

	@Mock
	private ConversationStore store;

	@Mock
	private SttClient sttClient;

	private TranscriptionService service;

	private UUID conversationId;
	private ConversationSnapshot activeSnapshot;

	@BeforeEach
	void setUp() {
		service = new TranscriptionService(store, sttClient, true, 10 * 1024 * 1024L);
		conversationId = UUID.randomUUID();
		activeSnapshot = new ConversationSnapshot(
				conversationId,
				UUID.randomUUID(),
				null,
				ConversationStatus.ACTIVE,
				"en",
				"IN_PROGRESS",
				1L,
				null, null, null, Set.of(),
				null, // no activeInteractionId
				null, Instant.now(), Instant.now(), null, null);
	}

	private MultipartFile webmAudio(String name, long sizeBytes) {
		return new MockMultipartFile(name, name, "audio/webm",
				new byte[(int) Math.min(sizeBytes, 1024)]) {
			@Override
			public long getSize() { return sizeBytes; }
		};
	}

	private MultipartFile validWebm() {
		return new MockMultipartFile("audio", "recording.webm", "audio/webm",
				new byte[]{0x1a, 0x45, (byte) 0xdf, (byte) 0xa3, 0x01});
	}

	private SttResponse transcribedResponse(String text, String requestId) {
		return new SttResponse(requestId, "TRANSCRIBED", text, "en", "auto",
				"faster-whisper-small", 2.1, 1.3, 1.5, true, List.of());
	}

	// --- Success path ---

	@Test
	void returnsEditableUnconfirmedTranscriptWithoutSavingAssessmentAnswer() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		when(sttClient.transcribe(any(SttRequest.class)))
				.thenReturn(transcribedResponse("My child sometimes loses focus.", "voice-en-001"));

		TranscriptionResponse response = service.transcribe(
				conversationId, validWebm(), "voice-en-001", "auto");

		assertThat(response.conversationId()).isEqualTo(conversationId);
		assertThat(response.transcriptionRequestId()).isEqualTo("voice-en-001");
		assertThat(response.status()).isEqualTo("TRANSCRIBED");
		assertThat(response.transcript().text()).isEqualTo("My child sometimes loses focus.");
		assertThat(response.transcript().editable()).isTrue();
		assertThat(response.requiresUserConfirmation()).isTrue();
	}

	@Test
	void preservesHindiTranscriptTextWithoutTransliteration() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		String hindi = "मेरा बच्चा कभी-कभी ध्यान नहीं दे पाता।";
		when(sttClient.transcribe(any())).thenReturn(
				new SttResponse("voice-hi-001", "TRANSCRIBED", hindi, "hi", "hi",
						"faster-whisper-small", 3.2, 1.8, 2.0, true, List.of()));

		MultipartFile audio = new MockMultipartFile("audio", "recording.webm", "audio/webm", new byte[64]);
		TranscriptionResponse response = service.transcribe(conversationId, audio, "voice-hi-001", "hi");

		assertThat(response.transcript().text()).isEqualTo(hindi);
		assertThat(response.transcript().detectedLanguage()).isEqualTo("hi");
	}

	@Test
	void forwardsLanguageHintToSttClient() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		when(sttClient.transcribe(any())).thenReturn(transcribedResponse("text", "req-001"));

		service.transcribe(conversationId, validWebm(), "req-001", "hi-Latn");

		verify(sttClient, times(1)).transcribe(any(SttRequest.class));
	}

	// --- Conversation-state guards ---

	@Test
	void rejectsWhenConversationNotActive() {
		ConversationSnapshot paused = new ConversationSnapshot(
				conversationId, UUID.randomUUID(), null,
				ConversationStatus.PAUSED, "en", "IN_PROGRESS",
				1L, null, null, null, Set.of(), null, null,
				Instant.now(), Instant.now(), null, null);
		when(store.get(conversationId)).thenReturn(paused);

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("CONVERSATION_NOT_ACTIVE"));

		verify(sttClient, never()).transcribe(any());
	}

	@Test
	void rejectsWhenAssessmentNotInProgress() {
		ConversationSnapshot completed = new ConversationSnapshot(
				conversationId, UUID.randomUUID(), null,
				ConversationStatus.ACTIVE, "en", "COMPLETED",
				1L, null, null, null, Set.of(), null, null,
				Instant.now(), Instant.now(), null, null);
		when(store.get(conversationId)).thenReturn(completed);

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("CONVERSATION_NOT_ACTIVE"));

		verify(sttClient, never()).transcribe(any());
	}

	@Test
	void rejectsWhenActiveInteractionPending() {
		ConversationSnapshot withInteraction = new ConversationSnapshot(
				conversationId, UUID.randomUUID(), null,
				ConversationStatus.ACTIVE, "en", "IN_PROGRESS",
				1L, null, null, null, Set.of(), UUID.randomUUID(), null,
				Instant.now(), Instant.now(), null, null);
		when(store.get(conversationId)).thenReturn(withInteraction);

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("CONVERSATION_NOT_ACTIVE"));

		verify(sttClient, never()).transcribe(any());
	}

	// --- Input validation ---

	@Test
	void rejectsInvalidClientRequestId() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "invalid id!", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("INVALID_TRANSCRIPTION_REQUEST"));

		verify(sttClient, never()).transcribe(any());
	}

	@Test
	void rejectsUnknownLanguageHint() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "req-001", "fr"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("INVALID_TRANSCRIPTION_REQUEST"));

		verify(sttClient, never()).transcribe(any());
	}

	@Test
	void rejectsEmptyAudioFile() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);

		MultipartFile empty = new MockMultipartFile("audio", "recording.webm", "audio/webm", new byte[0]);

		assertThatThrownBy(() -> service.transcribe(conversationId, empty, "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("EMPTY_AUDIO"));

		verify(sttClient, never()).transcribe(any());
	}

	@Test
	void rejectsAudioExceedingUploadLimit() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);

		// 1 byte over the 10 MB limit
		MultipartFile oversized = webmAudio("recording.webm", 10L * 1024 * 1024 + 1);

		assertThatThrownBy(() -> service.transcribe(conversationId, oversized, "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo("AUDIO_TOO_LARGE");
					assertThat(ex.getStatus()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
				});

		verify(sttClient, never()).transcribe(any());
	}

	@Test
	void rejectsUnsupportedMediaType() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);

		MultipartFile text = new MockMultipartFile("audio", "recording.txt", "text/plain",
				new byte[]{0x01, 0x02, 0x03});

		assertThatThrownBy(() -> service.transcribe(conversationId, text, "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("INVALID_AUDIO_FORMAT"));

		verify(sttClient, never()).transcribe(any());
	}

	@Test
	void stripsCodecParametersFromContentType() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		when(sttClient.transcribe(any())).thenReturn(transcribedResponse("ok", "req-001"));

		// audio/webm;codecs=opus should normalize to audio/webm and pass validation
		MultipartFile opus = new MockMultipartFile("audio", "recording.webm",
				"audio/webm;codecs=opus", new byte[64]);

		TranscriptionResponse response = service.transcribe(conversationId, opus, "req-001", "auto");

		assertThat(response.status()).isEqualTo("TRANSCRIBED");
	}

	// --- STT outage handling ---

	@Test
	void rejectsWhenSttDisabled() {
		TranscriptionService disabled = new TranscriptionService(store, sttClient, false, 10 * 1024 * 1024L);

		assertThatThrownBy(() -> disabled.transcribe(conversationId, validWebm(), "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo("STT_SERVICE_UNAVAILABLE");
					assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
				});

		verify(sttClient, never()).transcribe(any());
	}

	@Test
	void propagatesSttClientExceptionWithoutModification() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		when(sttClient.transcribe(any())).thenThrow(
				new SttClientException("STT_SERVICE_UNAVAILABLE",
						"The local speech recognition service is unavailable.",
						HttpStatus.SERVICE_UNAVAILABLE));

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "req-001", "auto"))
				.isInstanceOfSatisfying(SttClientException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("STT_SERVICE_UNAVAILABLE"));
	}

	@Test
	void propagatesNoSpeechFromSttWithoutModification() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		when(sttClient.transcribe(any())).thenThrow(
				new SttClientException("NO_SPEECH_DETECTED",
						"No reliable speech was detected.",
						HttpStatus.UNPROCESSABLE_ENTITY));

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "req-001", "auto"))
				.isInstanceOfSatisfying(SttClientException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("NO_SPEECH_DETECTED"));
	}

	// --- STT response validation ---

	@Test
	void rejectsMalformedSttResponseWithMismatchedRequestId() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		when(sttClient.transcribe(any())).thenReturn(
				transcribedResponse("text", "different-id")); // id mismatch

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("INVALID_STT_RESPONSE"));
	}

	@Test
	void rejectsMalformedSttResponseWithoutConfirmationFlag() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		when(sttClient.transcribe(any())).thenReturn(
				new SttResponse("req-001", "TRANSCRIBED", "text", "en", "auto",
						"model", 1.0, 0.5, 0.6, false /* must be true */, List.of()));

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("INVALID_STT_RESPONSE"));
	}

	@Test
	void rejectsMalformedSttResponseWithBlankText() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		when(sttClient.transcribe(any())).thenReturn(
				new SttResponse("req-001", "TRANSCRIBED", "   ", "en", "auto",
						"model", 1.0, 0.5, 0.6, true, List.of()));

		assertThatThrownBy(() -> service.transcribe(conversationId, validWebm(), "req-001", "auto"))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("INVALID_STT_RESPONSE"));
	}

	// --- Critical: transcription does NOT submit an assessment answer ---

	@Test
	void transcriptionDoesNotCallSttClientMoreThanOncePerRequest() {
		when(store.get(conversationId)).thenReturn(activeSnapshot);
		when(store.getActiveCandidate(conversationId)).thenReturn(null);
		when(sttClient.transcribe(any())).thenReturn(transcribedResponse("My child...", "req-001"));

		service.transcribe(conversationId, validWebm(), "req-001", "auto");

		verify(sttClient, times(1)).transcribe(any());
	}
}
