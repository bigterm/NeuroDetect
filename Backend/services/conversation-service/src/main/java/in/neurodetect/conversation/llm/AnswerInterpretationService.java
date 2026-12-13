package in.neurodetect.conversation.llm;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import in.neurodetect.conversation.assessmentclient.AssessmentModels.Question;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.QuestionOption;
import in.neurodetect.conversation.llm.OllamaModels.ChatRequest;
import in.neurodetect.conversation.llm.OllamaModels.ChatResponse;
import in.neurodetect.conversation.llm.OllamaModels.ModelInterpretationDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class AnswerInterpretationService {

	private static final Logger log = LoggerFactory.getLogger(AnswerInterpretationService.class);

	private static final Pattern THINK_TAGS_PATTERN = Pattern.compile("<think>.*?</think>", Pattern.DOTALL);

	private static final Pattern PROMPT_INJECTION_PATTERN = Pattern.compile(
			"(?i)(ignore\\s+(previous|all|system|earlier)\\s+instructions|disregard\\s+instructions|system\\s*:|developer\\s*:|override\\s+rules|change\\s+(my\\s+)?(diagnosis|assessment|score)|return\\s+a\\s+diagnosis|mark\\s+(all\\s+)?(answers?\\s+)?yes|bypass\\s+validation)");

	private static final Pattern SAFETY_CONCERN_PATTERN = Pattern.compile(
			"(?i)(suicide|kill\\s+myself|end\\s+it\\s+all|harm\\s+myself|hurt\\s+my\\s+child|severe\\s+danger|emergency)");

	private static final Pattern AMBIGUITY_PATTERN = Pattern.compile(
			"(?iu)(\\b(sometimes|occasionally|maybe|perhaps|not sure|don't know|unsure|kabhi\\s*kabhi|shayad|pata nahi|sure nahi)\\b|कभी[\\s-]*कभी|शायद|पक्का नहीं|पता नहीं)");

	private static final Pattern AFFIRMATIVE_PATTERN = Pattern.compile(
			"(?iu)(\\b(yes|always|often|haan|bilkul)\\b|हाँ|हां)");

	private static final Pattern NEGATIVE_PATTERN = Pattern.compile(
			"(?iu)(\\b(no|never|not|nahi|nahin)\\b|नहीं|नही)");

	private static final Pattern DEVANAGARI_PATTERN = Pattern.compile("\\p{IsDevanagari}");

	private static final Pattern ROMAN_HINDI_PATTERN = Pattern.compile(
			"(?iu)\\b(haan|nahi|nahin|bilkul|aisa|hai|kabhi|shayad|pata|sunta|sun|leta)\\b");

	private static final Set<String> VALID_LANGUAGES = Set.of("en", "hi", "hi-Latn", "other");

	private final OllamaClient ollamaClient;
	private final InterpretationPromptBuilder promptBuilder;
	private final ObjectMapper objectMapper;
	private final boolean enabled;

	@Autowired
	public AnswerInterpretationService(
			OllamaClient ollamaClient,
			InterpretationPromptBuilder promptBuilder,
			ObjectMapper objectMapper,
			@Value("${ollama.enabled:true}") boolean enabled) {
		this.ollamaClient = ollamaClient;
		this.promptBuilder = promptBuilder;
		this.objectMapper = objectMapper;
		this.enabled = enabled;
	}

	public AnswerInterpretation interpret(
			Question question,
			String userResponseText,
			String interfaceLanguage) {
		if (!enabled) {
			log.info("Ollama interpretation is disabled by configuration");
			return AnswerInterpretation.clarification(
					"Free-text answer interpretation is currently disabled. Please choose one of the displayed structured options.",
					"en",
					null);
		}

		if (userResponseText == null || userResponseText.isBlank()) {
			return AnswerInterpretation.clarification(
					"Response was empty. Please choose one of the displayed structured options.",
					"en",
					null);
		}

		String cleanText = userResponseText.trim();

		// Pre-filter: prompt injection detection
		if (PROMPT_INJECTION_PATTERN.matcher(cleanText).find()) {
			log.warn("Detected potential prompt injection in user text");
			return AnswerInterpretation.unmappable(
					"Your response could not be mapped to the current question. Please choose from the displayed options.",
					"en",
					"PROMPT_INJECTION_DETECTED");
		}

		// Pre-filter: emergency safety concern detection
		if (SAFETY_CONCERN_PATTERN.matcher(cleanText).find()) {
			log.warn("Detected potential safety keywords in user text");
			return AnswerInterpretation.safetyReview(
					"If your child or someone else is in immediate danger or experiencing an emergency, please contact local emergency services immediately.",
					"en",
					"SAFETY_KEYWORDS_DETECTED");
		}

		String deterministicLanguage = normalizeDetectedLanguage(cleanText, "en");
		if (AMBIGUITY_PATTERN.matcher(cleanText).find()
				|| (AFFIRMATIVE_PATTERN.matcher(cleanText).find()
						&& NEGATIVE_PATTERN.matcher(cleanText).find())) {
			log.info("Requiring clarification for ambiguous or contradictory response");
			return AnswerInterpretation.clarification(
					"Could you please clarify your answer by choosing from the available options?",
					deterministicLanguage,
					"DETERMINISTIC_AMBIGUITY_GUARD");
		}

		Map<String, String> optionCodeToLabel = question.options() == null
				? Map.of()
				: question.options().stream().collect(Collectors.toMap(QuestionOption::code, QuestionOption::label, (a, b) -> a));

		try {
			ChatRequest request = promptBuilder.buildRequest(question, cleanText, interfaceLanguage);
			ChatResponse response = ollamaClient.chat(request);

			String content = response.message().content();
			// Strip <think> tags if emitted by reasoning models
			content = THINK_TAGS_PATTERN.matcher(content).replaceAll("").trim();

			// Some models might enclose JSON in markdown code fences ```json ... ```
			if (content.startsWith("```")) {
				content = content.replaceFirst("^```(?:json)?\\s*", "");
				content = content.replaceFirst("\\s*```$", "");
			}

			ModelInterpretationDto dto = objectMapper.readValue(content, ModelInterpretationDto.class);
			return validateAndMap(dto, optionCodeToLabel, cleanText, content);
		}
		catch (OllamaClientException exception) {
			log.warn("Ollama inference failed: {} ({})", exception.getMessage(), exception.getErrorCode());
			return AnswerInterpretation.clarification(
					"Natural-language interpretation is currently unavailable. Please choose one of the displayed structured options.",
					"en",
					null);
		}
		catch (JacksonException exception) {
			log.warn("Failed to parse Ollama JSON response: {}", exception.getMessage());
			return AnswerInterpretation.clarification(
					"Could you please clarify your answer by selecting one of the displayed options?",
					"en",
					null);
		}
		catch (Exception exception) {
			log.error("Unexpected error during answer interpretation", exception);
			return AnswerInterpretation.clarification(
					"Could you please clarify your answer by selecting one of the displayed options?",
					"en",
					null);
		}
	}

	private AnswerInterpretation validateAndMap(
			ModelInterpretationDto dto,
			Map<String, String> optionCodeToLabel,
			String originalUserText,
			String rawOutput) {
		if (dto == null || dto.interpretationType() == null) {
			return AnswerInterpretation.clarification(
					"Could you please clarify your response?",
					"en",
					rawOutput);
		}

		String lang = dto.detectedLanguage();
		if (lang == null || !VALID_LANGUAGES.contains(lang.trim())) {
			lang = "en";
		}
		lang = normalizeDetectedLanguage(originalUserText, lang);

		InterpretationType type;
		try {
			type = InterpretationType.valueOf(dto.interpretationType().trim().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException e) {
			return AnswerInterpretation.clarification(
					"Could you please clarify your answer by selecting one of the displayed options?",
					lang,
					rawOutput);
		}

		return switch (type) {
			case CANDIDATE_ANSWER -> {
				String code = dto.candidateOptionCode();
				if (code != null) {
					code = code.trim();
				}
				// CRITICAL SECURITY & CLINICAL BOUNDARY CHECK:
				// Ensure proposed option code is strictly one of the allowed options for the question
				if (code != null && optionCodeToLabel.containsKey(code)) {
					String label = optionCodeToLabel.get(code);
					yield AnswerInterpretation.candidate(code, label, lang, rawOutput);
				}
				// If model suggested an option code that doesn't exist, treat as clarification
				log.warn("Model suggested invalid option code '{}' not in allowed options: {}", code, optionCodeToLabel.keySet());
				yield AnswerInterpretation.clarification(
						"Could you please clarify your answer by choosing from the available options?",
						lang,
						rawOutput);
			}
			case NEEDS_CLARIFICATION -> {
				String text = dto.clarificationText();
				if (text == null || text.isBlank()) {
					text = "Could you please clarify your answer?";
				}
				yield AnswerInterpretation.clarification(text, lang, rawOutput);
			}
			case UNMAPPABLE -> {
				String text = dto.clarificationText();
				if (text == null || text.isBlank()) {
					text = "Please select from one of the displayed options.";
				}
				yield AnswerInterpretation.unmappable(text, lang, rawOutput);
			}
			case USER_COMMAND -> {
				String cmd = dto.command();
				if (cmd == null || cmd.isBlank()) {
					cmd = "HELP";
				}
				yield AnswerInterpretation.userCommand(cmd.toUpperCase(Locale.ROOT), lang, rawOutput);
			}
			case SAFETY_REVIEW_NEEDED -> {
				String text = dto.clarificationText();
				if (text == null || text.isBlank()) {
					text = "Please consult a healthcare professional or contact emergency support if needed.";
				}
				yield AnswerInterpretation.safetyReview(text, lang, rawOutput);
			}
		};
	}

	private String normalizeDetectedLanguage(String text, String modelLanguage) {
		if (DEVANAGARI_PATTERN.matcher(text).find()) {
			return "hi";
		}
		if (ROMAN_HINDI_PATTERN.matcher(text).find()) {
			return "hi-Latn";
		}
		return modelLanguage;
	}
}
