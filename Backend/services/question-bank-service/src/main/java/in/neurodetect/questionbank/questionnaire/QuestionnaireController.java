package in.neurodetect.questionbank.questionnaire;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/questionnaires")
public class QuestionnaireController {

	private final QuestionnaireQueryService questionnaireQueryService;

	public QuestionnaireController(QuestionnaireQueryService questionnaireQueryService) {
		this.questionnaireQueryService = questionnaireQueryService;
	}

	@GetMapping
	public List<QuestionnaireSummaryResponse> listPublishedQuestionnaires() {
		return questionnaireQueryService.listPublished();
	}

	@GetMapping("/{code}")
	public QuestionnaireMetadataResponse getQuestionnaire(@PathVariable String code) {
		return questionnaireQueryService.getMetadata(code);
	}
}
