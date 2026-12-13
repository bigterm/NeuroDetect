package in.neurodetect.conversation.synthesis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import in.neurodetect.conversation.conversation.ConversationApiModels.ConversationResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.MessageView;
import in.neurodetect.conversation.conversation.ConversationApiModels.NextAction;
import in.neurodetect.conversation.conversation.ConversationApiModels.OptionView;
import in.neurodetect.conversation.conversation.ConversationApiModels.QuestionView;
import in.neurodetect.conversation.conversation.ConversationService;
import in.neurodetect.conversation.conversation.ConversationStatus;
import in.neurodetect.conversation.exception.ApiException;
import in.neurodetect.conversation.synthesis.TtsModels.QuestionAudio;
import in.neurodetect.conversation.synthesis.TtsModels.TtsAudio;
import in.neurodetect.conversation.synthesis.TtsModels.TtsRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class QuestionAudioServiceTests {

	private static final String QUESTION_ID = "DEV-COMMON-001";
	private static final String QUESTION_TEXT =
			"Synthetic development fixture only: confirm the general context item.";

	@Mock
	private ConversationService conversationService;

	@Mock
	private TtsClient ttsClient;

	private UUID conversationId;
	private QuestionAudioService service;

	@BeforeEach
	void setUp() {
		conversationId = UUID.randomUUID();
		service = new QuestionAudioService(conversationService, ttsClient, true, "synthetic-model-v1");
	}

	@Test
	void synthesizesOnlyTheExactAuthoritativeQuestionText() {
		when(conversationService.current(conversationId)).thenReturn(current("en"));
		when(ttsClient.synthesize(any())).thenReturn(audio("en"));

		QuestionAudio result = service.synthesize(conversationId, QUESTION_ID, 1, "en");

		ArgumentCaptor<TtsRequest> request = ArgumentCaptor.forClass(TtsRequest.class);
		verify(ttsClient).synthesize(request.capture());
		assertThat(request.getValue().text()).isEqualTo(QUESTION_TEXT);
		assertThat(request.getValue().language()).isEqualTo("en");
		assertThat(request.getValue().synthesisRequestId()).startsWith("question-");
		assertThat(result.audio().content()).isEqualTo(audio("en").content());
		assertThat(result.cacheHit()).isFalse();
	}

	@Test
	void cachesAudioByQuestionVersionLanguageAndExactText() {
		when(conversationService.current(conversationId)).thenReturn(current("en"));
		when(ttsClient.synthesize(any())).thenReturn(audio("en"));

		QuestionAudio first = service.synthesize(conversationId, QUESTION_ID, 1, "en");
		QuestionAudio second = service.synthesize(conversationId, QUESTION_ID, 1, "en");

		assertThat(first.cacheHit()).isFalse();
		assertThat(second.cacheHit()).isTrue();
		verify(ttsClient, times(1)).synthesize(any());
	}

	@Test
	void rejectsStaleQuestionWithoutCallingTts() {
		when(conversationService.current(conversationId)).thenReturn(current("en"));

		assertThatThrownBy(() -> service.synthesize(conversationId, "DEV-STALE-999", 1, "en"))
				.isInstanceOfSatisfying(ApiException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("QUESTION_VERSION_MISMATCH"));
		verify(ttsClient, never()).synthesize(any());
	}

	@Test
	void rejectsUnapprovedLanguageWithoutTranslatingOrCallingTts() {
		when(conversationService.current(conversationId)).thenReturn(current("en"));

		assertThatThrownBy(() -> service.synthesize(conversationId, QUESTION_ID, 1, "hi"))
				.isInstanceOfSatisfying(ApiException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("TTS_LANGUAGE_UNAVAILABLE"));
		verify(ttsClient, never()).synthesize(any());
	}

	@Test
	void rejectsAudioOutsideAnActiveQuestion() {
		ConversationResponse paused = new ConversationResponse(
				conversationId, UUID.randomUUID(), ConversationStatus.PAUSED, "IN_PROGRESS", "en",
				NextAction.PAUSED, null, null, null, 1, null, true);
		when(conversationService.current(conversationId)).thenReturn(paused);

		assertThatThrownBy(() -> service.synthesize(conversationId, QUESTION_ID, 1, "en"))
				.isInstanceOfSatisfying(ApiException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("QUESTION_AUDIO_UNAVAILABLE"));
		verify(ttsClient, never()).synthesize(any());
	}

	@Test
	void canBeDisabledWithoutReadingOrChangingConversationState() {
		QuestionAudioService disabled = new QuestionAudioService(
				conversationService, ttsClient, false, "synthetic-model-v1");

		assertThatThrownBy(() -> disabled.synthesize(conversationId, QUESTION_ID, 1, "en"))
				.isInstanceOfSatisfying(ApiException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("TTS_SERVICE_UNAVAILABLE"));
		verify(conversationService, never()).current(any());
		verify(ttsClient, never()).synthesize(any());
	}

	private ConversationResponse current(String language) {
		MessageView message = new MessageView(
				UUID.randomUUID(), 9, "ASSISTANT", "QUESTION", QUESTION_TEXT, language,
				QUESTION_ID, "DEV_COMMON_FIXTURE", 1, Instant.now());
		QuestionView question = new QuestionView(
				QUESTION_ID, "DEV_COMMON_FIXTURE", 1, "SINGLE_CHOICE",
				List.of(new OptionView("YES", "Yes"), new OptionView("NO", "No")),
				"SYNTHETIC_TEST_ONLY");
		return new ConversationResponse(
				conversationId, UUID.randomUUID(), ConversationStatus.ACTIVE, "IN_PROGRESS", language,
				NextAction.AWAIT_USER_INPUT, message, question, null, 1, null, true);
	}

	private TtsAudio audio(String language) {
		return new TtsAudio(
				new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'A', 'V', 'E',
						0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
						0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1},
				"audio/wav", "synthetic-piper", language, 1.5, 0.2);
	}
}
