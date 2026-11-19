package in.neurodetect.questionbank.question;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class QuestionController {

	private final QuestionQueryService questionQueryService;

	public QuestionController(QuestionQueryService questionQueryService) {
		this.questionQueryService = questionQueryService;
	}

	@GetMapping("/questionnaires/{code}/versions/{version}/questions")
	public QuestionPageResponse getQuestions(
			@PathVariable String code,
			@PathVariable int version,
			@RequestParam(defaultValue = "en") String language,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return questionQueryService.getPublishedQuestions(code, version, language, page, size);
	}

	@GetMapping("/questions/{questionId}")
	public QuestionDetailResponse getQuestion(
			@PathVariable String questionId,
			@RequestParam(defaultValue = "en") String language) {
		return questionQueryService.getPublishedQuestion(questionId, language);
	}
}
