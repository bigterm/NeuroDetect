package in.neurodetect.assessment.questionbank;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import in.neurodetect.assessment.routing.PolicyQuestion;
import in.neurodetect.assessment.routing.QuestionReference;
import in.neurodetect.assessment.routing.SyntheticRoutingPolicyProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("test & !integration & !production")
public class SyntheticQuestionBankGateway implements QuestionBankGateway {

	private final Map<String, PolicyQuestion> questions;

	public SyntheticQuestionBankGateway(SyntheticRoutingPolicyProvider policyProvider) {
		this.questions = policyProvider.currentPolicy().questions().stream()
				.collect(Collectors.toUnmodifiableMap(
						question -> question.reference().questionId(),
						Function.identity()));
	}

	@Override
	public List<PublishedQuestionnaire> listPublishedQuestionnaires() {
		return questions.values().stream()
				.map(PolicyQuestion::reference)
				.map(reference -> new PublishedQuestionnaire(
						reference.questionnaireCode(),
						reference.questionnaireVersion()))
				.distinct()
				.sorted(Comparator.comparing(PublishedQuestionnaire::code))
				.toList();
	}

	@Override
	public List<PublishedQuestion> listPublishedQuestions(String questionnaireCode, int version, int limit) {
		return questions.values().stream()
				.map(PolicyQuestion::reference)
				.filter(reference -> reference.questionnaireCode().equals(questionnaireCode)
						&& reference.questionnaireVersion() == version)
				.sorted(Comparator.comparing(QuestionReference::questionId))
				.limit(limit)
				.map(reference -> {
					PolicyQuestion question = questions.get(reference.questionId());
					return new PublishedQuestion(
							reference.questionId(),
							question.priority(),
							question.domain().name(),
							question.responseSchema().responseFormat());
				})
				.toList();
	}

	@Override
	public QuestionContent getQuestion(QuestionReference reference, String language) {
		String validLang = (language == null || language.isBlank()) ? "en" : language;
		if (!Set.of("en", "hi", "hi-Latn").contains(validLang)) {
			throw new InvalidQuestionContentException(
					"TRANSLATION_UNAVAILABLE",
					"The synthetic development fixture is available only in en, hi, and hi-Latn");
		}
		PolicyQuestion policyQuestion = questions.get(reference.questionId());
		if (policyQuestion == null || !policyQuestion.reference().equals(reference)) {
			throw new InvalidQuestionContentException(
					"QUESTION_NOT_FOUND",
					"The synthetic question fixture was not found");
		}
		return new QuestionContent(
				reference,
				validLang,
				textFor(reference.questionId(), validLang),
				policyQuestion.responseSchema().responseFormat(),
				policyQuestion.responseSchema().allowedValues().stream()
						.sorted()
						.map(code -> new QuestionOption(code, labelFor(code, validLang)))
						.toList(),
				"SYNTHETIC_TEST_ONLY");
	}

	private String labelFor(String code, String language) {
		if ("hi".equals(language)) {
			return switch (code) {
				case "YES" -> "हाँ";
				case "NO" -> "नहीं";
				case "NOT_APPLICABLE" -> "लागू नहीं";
				default -> code;
			};
		}
		if ("hi-Latn".equals(language)) {
			return switch (code) {
				case "YES" -> "Haan";
				case "NO" -> "Nahi";
				case "NOT_APPLICABLE" -> "Lagu nahi";
				default -> code;
			};
		}
		return switch (code) {
			case "YES" -> "Yes";
			case "NO" -> "No";
			case "NOT_APPLICABLE" -> "Not applicable";
			default -> code;
		};
	}

	private String textFor(String questionId, String language) {
		if ("hi".equals(language)) {
			return switch (questionId) {
				case "DEV-COMMON-001" -> "समान आयु के अन्य बच्चों की तुलना में, क्या आपके बच्चे को बातचीत करने, सामाजिक मेलजोल या ध्यान केंद्रित रखने में कठिनाई होती है?";
				case "DEV-COMMON-002" -> "क्या ये विकासात्मक या व्यवहार संबंधी अंतर आपके बच्चे की दैनिक दिनचर्या, सीखने या पारिवारिक जीवन को प्रभावित करते हैं?";
				case "DEV-SAFETY-001" -> "क्या आपका बच्चा वर्तमान में स्वयं को गंभीर चोट पहुँचाने, तीव्र आक्रामकता या तत्काल चिकित्सीय हस्तक्षेप की आवश्यकता वाले आपातकालीन व्यवहार प्रदर्शित करता है?";
				case "DEV-ASD-001" -> "क्या आपके बच्चे को अपना नाम पुकारे जाने पर प्रतिक्रिया देने, खुशी साझा करने या सामाजिक बातचीत के दौरान आँख मिलाने में कठिनाई होती है?";
				case "DEV-ADHD-001" -> "क्या आपके बच्चे को कार्यों या खेल गतिविधियों पर ध्यान केंद्रित रखने में कठिनाई होती है, आसानी से ध्यान भटक जाता है या काम अधूरा छोड़ देते हैं?";
				case "DEV-AGE-001" -> "क्या ये विकासात्मक, संवाद या ध्यान संबंधी अंतर 6 वर्ष की आयु से पहले दिखाई देने लगे थे?";
				case "DEV-ASD-002" -> "क्या आपका बच्चा दोहराव वाली शारीरिक हरकतें (जैसे हाथ हिलाना या झूलना) दिखाता है या दिनचर्या बदलने पर अत्यधिक परेशान होता है?";
				case "DEV-ADHD-002" -> "क्या आपका बच्चा अक्सर बेचैन रहता है, शांत बैठने में कठिनाई महसूस करता है, या लगातार ऐसे चलता रहता है मानो मोटर द्वारा संचालित हो?";
				case "DEV-COMBINED-001" -> "क्या आपका बच्चा सामाजिक संवाद में चुनौतियों और आवेग नियंत्रण या अतिसक्रियता दोनों में एक साथ कठिनाई का अनुभव करता है?";
				default -> "विकासात्मक स्क्रीनिंग प्रश्न: " + questionId;
			};
		}
		if ("hi-Latn".equals(language)) {
			return switch (questionId) {
				case "DEV-COMMON-001" -> "Apni age ke bacchon ke mukable, kya aapke child ko baat karne, social interaction ya attention maintain karne me dikkat hoti hai?";
				case "DEV-COMMON-002" -> "Kya ye developmental ya behavioral differences aapke child ke daily routine, learning, ya family life ko affect karte hain?";
				case "DEV-SAFETY-001" -> "Kya aapka child abhi severe self-harm, acute safety risk, ya immediate medical attention ki jarurat wale behavior dikhata hai?";
				case "DEV-ASD-001" -> "Kya aapke child ko apna naam pukare jane par respond karne, khushi share karne ya eye contact banane me dikkat hoti hai?";
				case "DEV-ADHD-001" -> "Kya aapke child ko tasks ya khel me focus banaye rakhne me dikkat hoti hai, easily distract ho jate hain ya kaam adhoora chhod dete hain?";
				case "DEV-AGE-001" -> "Kya ye developmental, communication ya attention related differences 6 saal ki age se pehle notice hone lage the?";
				case "DEV-ASD-002" -> "Kya aapka child repetitive movements (jaise hand flapping ya rocking) dikhata hai ya routine badalne par bahut upset ho jata hai?";
				case "DEV-ADHD-002" -> "Kya aapka child aksar restless rehta hai, baithne me dikkat hoti hai, ya hamesha motor ki tarah active rehta hai?";
				case "DEV-COMBINED-001" -> "Kya aapke child ko social communication ke sath impulse control ya hyperactivity dono me ek sath dikkat hoti hai?";
				default -> "Developmental screening question: " + questionId;
			};
		}
		return switch (questionId) {
			case "DEV-COMMON-001" -> "Compared to other children of the same age, does your child have difficulty with communication, social interaction, or sustaining attention?";
			case "DEV-COMMON-002" -> "Do these developmental or behavioral differences significantly affect your child's daily routines, learning, or family life?";
			case "DEV-SAFETY-001" -> "Does your child currently demonstrate any severe self-injurious behaviour, acute safety risks, or medical emergencies requiring immediate clinical intervention?";
			case "DEV-ASD-001" -> "Does your child have difficulty responding to their name, sharing enjoyment, or using eye contact during social interactions?";
			case "DEV-ADHD-001" -> "Does your child often struggle to hold attention on tasks or play activities, easily getting sidetracked or leaving activities unfinished?";
			case "DEV-AGE-001" -> "Were these developmental or behavioral differences first noticeable before 6 years of age?";
			case "DEV-ASD-002" -> "Does your child exhibit repetitive motor movements (such as hand-flapping or rocking) or show intense distress when routines change?";
			case "DEV-ADHD-002" -> "Is your child frequently restless, having trouble staying seated when expected, or constantly on the move as if driven by a motor?";
			case "DEV-COMBINED-001" -> "Does your child experience both social communication challenges and difficulties with impulse control or hyperactivity together?";
			default -> "Clinical screening question: " + questionId;
		};
	}
}
