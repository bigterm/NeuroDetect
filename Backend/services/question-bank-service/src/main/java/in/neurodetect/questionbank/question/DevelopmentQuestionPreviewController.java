package in.neurodetect.questionbank.question;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("local & !production")
@RequestMapping("/api/v1/dev/questionnaires")
public class DevelopmentQuestionPreviewController {

	private final QuestionQueryService questionQueryService;

	public DevelopmentQuestionPreviewController(QuestionQueryService questionQueryService) {
		this.questionQueryService = questionQueryService;
	}

	@GetMapping("/{code}/versions/{version}/questions")
	public DevelopmentQuestionPageResponse previewQuestions(
			@PathVariable String code,
			@PathVariable int version,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return questionQueryService.getDevelopmentPreview(code, version, page, size);
	}
}
