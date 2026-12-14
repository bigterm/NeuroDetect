package in.neurodetect.conversation.synthesis;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.conversation.conversation.ConversationApiModels.ConversationResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.QuestionView;
import in.neurodetect.conversation.conversation.ConversationService;
import in.neurodetect.conversation.exception.ApiException;
import in.neurodetect.conversation.synthesis.TtsModels.QuestionAudio;
import in.neurodetect.conversation.synthesis.TtsModels.TtsAudio;
import in.neurodetect.conversation.synthesis.TtsModels.TtsRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class QuestionAudioService {

	private static final int MAX_CACHE_ENTRIES = 128;
	private final ConversationService conversationService;
	private final TtsClient ttsClient;
	private final boolean enabled;
	private final String cacheVersion;
	private final Map<CacheKey, TtsAudio> cache = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<CacheKey, TtsAudio> eldest) {
			return size() > MAX_CACHE_ENTRIES;
		}
	};

	public QuestionAudioService(
			ConversationService conversationService,
			TtsClient ttsClient,
			@Value("${tts.enabled:true}") boolean enabled,
			@Value("${tts.cache-version:piper-en-kristin-medium-hi-pratham-medium-v1}") String cacheVersion) {
		this.conversationService = conversationService;
		this.ttsClient = ttsClient;
		this.enabled = enabled;
		this.cacheVersion = cacheVersion;
	}

	public QuestionAudio synthesize(
			UUID conversationId,
			String questionId,
			int questionnaireVersion,
			String language) {
		if (!enabled) {
			throw error("TTS_SERVICE_UNAVAILABLE",
					"Question audio is disabled. You can continue reading and answering.",
					HttpStatus.SERVICE_UNAVAILABLE);
		}
		ConversationResponse current = conversationService.current(conversationId);
		QuestionView question = current.question();
		if (!"ACTIVE".equals(current.conversationStatus().name())
				|| !"IN_PROGRESS".equals(current.assessmentStatus())
				|| question == null || current.message() == null) {
			throw error("QUESTION_AUDIO_UNAVAILABLE",
					"Audio is available only for the current questionnaire question.", HttpStatus.CONFLICT);
		}
		if (!question.questionId().equals(questionId)
				|| question.questionnaireVersion() != questionnaireVersion) {
			throw error("QUESTION_VERSION_MISMATCH",
					"The requested question is no longer current.", HttpStatus.CONFLICT);
		}
		if (!current.message().language().equals(language) || !current.language().equals(language)) {
			throw error("TTS_LANGUAGE_UNAVAILABLE",
					"Approved question audio is unavailable in that language.", HttpStatus.UNPROCESSABLE_ENTITY);
		}
		String text = (question.voiceReadableText() != null && !question.voiceReadableText().isBlank())
				? question.voiceReadableText()
				: current.message().text();
		CacheKey key = new CacheKey(
				question.questionnaireCode(), question.questionnaireVersion(), question.questionId(), language,
				cacheVersion, text);
		synchronized (cache) {
			TtsAudio cached = cache.get(key);
			if (cached != null) return new QuestionAudio(cached, true);
		}
		String requestId = "question-" + UUID.randomUUID();
		TtsAudio audio = ttsClient.synthesize(new TtsRequest(text, language, requestId));
		if (!language.equals(audio.language())) {
			throw error("INVALID_TTS_RESPONSE",
					"The local speech service returned audio for the wrong language.", HttpStatus.BAD_GATEWAY);
		}
		synchronized (cache) {
			cache.put(key, audio);
		}
		return new QuestionAudio(audio, false);
	}

	private ApiException error(String code, String message, HttpStatus status) {
		return new ApiException(code, message, status);
	}

	private record CacheKey(
			String questionnaireCode,
			int questionnaireVersion,
			String questionId,
			String language,
			String cacheVersion,
			String exactText) {
	}
}
