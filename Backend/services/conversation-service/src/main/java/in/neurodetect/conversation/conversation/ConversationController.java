package in.neurodetect.conversation.conversation;

import java.net.URI;
import java.util.UUID;

import in.neurodetect.conversation.conversation.ConversationApiModels.CandidateActionRequest;
import in.neurodetect.conversation.conversation.ConversationApiModels.ConversationResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.ConversationSummaryResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.LifecycleRequest;
import in.neurodetect.conversation.conversation.ConversationApiModels.MessagePageResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.MessageRequest;
import in.neurodetect.conversation.conversation.ConversationApiModels.ProgressResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.StartConversationRequest;
import in.neurodetect.conversation.conversation.ConversationApiModels.UpdatePreferencesRequest;
import in.neurodetect.conversation.transcription.TranscriptionApiModels.TranscriptionResponse;
import in.neurodetect.conversation.transcription.TranscriptionService;
import in.neurodetect.conversation.synthesis.QuestionAudioService;
import in.neurodetect.conversation.synthesis.TtsModels.QuestionAudio;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;

@RestController
@Profile("!production")
@RequestMapping("/api/v1/conversations")
public class ConversationController {

	private final ConversationService conversationService;
	private final TranscriptionService transcriptionService;
	private final QuestionAudioService questionAudioService;

	public ConversationController(
			ConversationService conversationService,
			TranscriptionService transcriptionService,
			QuestionAudioService questionAudioService) {
		this.conversationService = conversationService;
		this.transcriptionService = transcriptionService;
		this.questionAudioService = questionAudioService;
	}

	@GetMapping(path = "/{conversationId}/questions/{questionId}/audio", produces = "audio/wav")
	ResponseEntity<byte[]> questionAudio(
			@PathVariable UUID conversationId,
			@PathVariable String questionId,
			@RequestParam int questionnaireVersion,
			@RequestParam String language) {
		QuestionAudio result = questionAudioService.synthesize(
				conversationId, questionId, questionnaireVersion, language);
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(result.audio().contentType()))
				.header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
				.header("X-TTS-Model", result.audio().model())
				.header("X-TTS-Language", result.audio().language())
				.header("X-TTS-Duration-Seconds", Double.toString(result.audio().durationSeconds()))
				.header("X-TTS-Inference-Seconds", Double.toString(result.audio().inferenceSeconds()))
				.header("X-TTS-Cache", result.cacheHit() ? "HIT" : "MISS")
				.body(result.audio().content());
	}

	@PostMapping
	ResponseEntity<ConversationResponse> start(@Valid @RequestBody StartConversationRequest request) {
		ConversationResponse response = conversationService.start(request);
		return ResponseEntity
				.created(URI.create("/api/v1/conversations/" + response.conversationId()))
				.body(response);
	}

	@GetMapping("/{conversationId}")
	ConversationSummaryResponse get(@PathVariable UUID conversationId) {
		return conversationService.get(conversationId);
	}

	@GetMapping("/{conversationId}/current")
	ConversationResponse current(@PathVariable UUID conversationId) {
		return conversationService.current(conversationId);
	}

	@PatchMapping("/{conversationId}/preferences")
	ConversationResponse updatePreferences(
			@PathVariable UUID conversationId,
			@Valid @RequestBody UpdatePreferencesRequest request) {
		return conversationService.updatePreferences(conversationId, request);
	}

	@PostMapping("/{conversationId}/messages")
	ConversationResponse message(
			@PathVariable UUID conversationId,
			@Valid @RequestBody MessageRequest request) {
		return conversationService.message(conversationId, request);
	}

	@PostMapping(path = "/{conversationId}/transcriptions", consumes = "multipart/form-data")
	TranscriptionResponse transcribe(
			@PathVariable UUID conversationId,
			@RequestParam MultipartFile audio,
			@RequestParam String clientRequestId,
			@RequestParam(defaultValue = "auto") String languageHint) {
		return transcriptionService.transcribe(
				conversationId,
				audio,
				clientRequestId,
				languageHint);
	}

	@GetMapping("/{conversationId}/messages")
	MessagePageResponse messages(
			@PathVariable UUID conversationId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size) {
		return conversationService.messages(conversationId, page, size);
	}

	@GetMapping("/{conversationId}/progress")
	ProgressResponse progress(@PathVariable UUID conversationId) {
		return conversationService.progress(conversationId);
	}

	@PostMapping("/{conversationId}/pause")
	ConversationResponse pause(
			@PathVariable UUID conversationId,
			@Valid @RequestBody LifecycleRequest request) {
		return conversationService.pause(conversationId, request);
	}

	@PostMapping("/{conversationId}/resume")
	ConversationResponse resume(
			@PathVariable UUID conversationId,
			@Valid @RequestBody LifecycleRequest request) {
		return conversationService.resume(conversationId, request);
	}

	@PostMapping("/{conversationId}/confirm")
	ConversationResponse confirm(
			@PathVariable UUID conversationId,
			@Valid @RequestBody CandidateActionRequest request) {
		return conversationService.confirm(conversationId, request);
	}

	@PostMapping("/{conversationId}/reject")
	ConversationResponse reject(
			@PathVariable UUID conversationId,
			@Valid @RequestBody CandidateActionRequest request) {
		return conversationService.reject(conversationId, request);
	}

	@PostMapping("/{conversationId}/submit")
	ConversationResponse submit(
			@PathVariable UUID conversationId,
			@Valid @RequestBody LifecycleRequest request) {
		return conversationService.submit(conversationId, request);
	}

	@DeleteMapping("/{conversationId}")
	public ResponseEntity<Void> delete(@PathVariable UUID conversationId) {
		conversationService.delete(conversationId);
		return ResponseEntity.noContent().build();
	}
}
