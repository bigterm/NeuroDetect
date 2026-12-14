package in.neurodetect.questionbank.question;

import java.util.List;

import in.neurodetect.questionbank.questionnaire.QuestionnaireQueryService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/service/questionnaires")
public class ServiceQuestionController {

	public static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final ServiceApiKeyVerifier apiKeyVerifier;
	private final QuestionnaireQueryService questionnaireQueryService;
	private final QuestionQueryService questionQueryService;
	private final ObjectProvider<IntegrationQuestionFixtureCatalog> fixtureCatalog;

	public ServiceQuestionController(
			ServiceApiKeyVerifier apiKeyVerifier,
			QuestionnaireQueryService questionnaireQueryService,
			QuestionQueryService questionQueryService,
			ObjectProvider<IntegrationQuestionFixtureCatalog> fixtureCatalog) {
		this.apiKeyVerifier = apiKeyVerifier;
		this.questionnaireQueryService = questionnaireQueryService;
		this.questionQueryService = questionQueryService;
		this.fixtureCatalog = fixtureCatalog;
	}

	@GetMapping
	public List<ServiceQuestionnaireResponse> listQuestionnaires(
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey) {
		apiKeyVerifier.verify(serviceKey);
		IntegrationQuestionFixtureCatalog catalog = fixtureCatalog.getIfAvailable();
		if (catalog != null) {
			return catalog.manifest();
		}
		return questionnaireQueryService.listPublished().stream()
				.map(item -> new ServiceQuestionnaireResponse(
						item.code(),
						item.publishedVersion(),
						"PUBLISHED"))
				.toList();
	}

	@GetMapping("/{code}/versions/{version}/questions")
	public QuestionPageResponse listPublishedQuestions(
			@PathVariable String code,
			@PathVariable int version,
			@RequestParam(defaultValue = "en") String language,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "15") int size,
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey) {
		apiKeyVerifier.verify(serviceKey);
		return questionQueryService.getPublishedQuestions(code, version, language, page, size);
	}

	@GetMapping("/{code}/versions/{version}/questions/{questionId}")
	public QuestionContractResponse getQuestion(
			@PathVariable String code,
			@PathVariable int version,
			@PathVariable String questionId,
			@RequestParam(defaultValue = "en") String language,
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey) {
		apiKeyVerifier.verify(serviceKey);
		IntegrationQuestionFixtureCatalog catalog = fixtureCatalog.getIfAvailable();
		if (catalog != null) {
			return catalog.get(code, version, questionId, language);
		}
		return questionQueryService.getAuthorizedVersionedQuestion(code, version, questionId, language);
	}

	@GetMapping("/adaptive-pool")
	public AdaptiveQuestionPoolResponse getAdaptiveQuestionPool(
			@RequestParam(defaultValue = "en") String language,
			@RequestParam(required = false) Integer ageMonths,
			@RequestParam(required = false) String category,
			@RequestParam(defaultValue = "false") boolean differentialOnly,
			@RequestParam(defaultValue = "false") boolean redFlagOnly,
			@RequestParam(defaultValue = "false") boolean includeDuplicates,
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey) {
		apiKeyVerifier.verify(serviceKey);
		return questionQueryService.getAdaptiveQuestionPool(
				language,
				ageMonths,
				category,
				differentialOnly,
				redFlagOnly,
				includeDuplicates);
	}
}
