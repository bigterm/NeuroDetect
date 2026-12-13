package in.neurodetect.assessment.multimodal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.assessment.assessment.AnswerSource;
import in.neurodetect.assessment.assessment.Assessment;
import in.neurodetect.assessment.assessment.AssessmentRepository;
import in.neurodetect.assessment.assessment.AssessmentResponse;
import in.neurodetect.assessment.assessment.AssessmentResponseRepository;
import in.neurodetect.assessment.assessment.ResponseRecordStatus;
import in.neurodetect.assessment.client.IdentityAccessClient;
import in.neurodetect.assessment.client.IdentityAccessClient.ChildView;
import in.neurodetect.assessment.exception.ApiException;
import in.neurodetect.assessment.multimodal.MultimodalModels.MultimodalAssessmentOverview;
import in.neurodetect.assessment.multimodal.MultimodalModels.NormalizedModalityOutput;
import in.neurodetect.assessment.routing.QuestionReference;
import in.neurodetect.assessment.screening.DoctorScreeningReview;
import in.neurodetect.assessment.screening.DoctorScreeningReviewRepository;
import in.neurodetect.assessment.screening.ScreeningResult;
import in.neurodetect.assessment.screening.ScreeningResultRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MultimodalOrchestrationService {

	private final AssessmentRepository assessmentRepository;
	private final AssessmentResponseRepository responseRepository;
	private final ScreeningResultRepository resultRepository;
	private final DoctorScreeningReviewRepository doctorReviewRepository;
	private final IdentityAccessClient identityClient;

	public MultimodalOrchestrationService(
			AssessmentRepository assessmentRepository,
			AssessmentResponseRepository responseRepository,
			ScreeningResultRepository resultRepository,
			DoctorScreeningReviewRepository doctorReviewRepository,
			IdentityAccessClient identityClient) {
		this.assessmentRepository = assessmentRepository;
		this.responseRepository = responseRepository;
		this.resultRepository = resultRepository;
		this.doctorReviewRepository = doctorReviewRepository;
		this.identityClient = identityClient;
	}

	@Transactional(readOnly = true)
	public MultimodalAssessmentOverview buildMultimodalOverview(UUID assessmentId) {
		return buildMultimodalOverview(null, assessmentId);
	}

	@Transactional(readOnly = true)
	public MultimodalAssessmentOverview buildMultimodalOverview(Jwt jwt, UUID assessmentId) {
		Assessment assessment = assessmentRepository.findById(assessmentId)
				.orElseThrow(() -> new ApiException("ASSESSMENT_NOT_FOUND", "Assessment not found: " + assessmentId, HttpStatus.NOT_FOUND));

		verifySessionAccess(jwt, assessment.getParticipantReference());

		QuestionReference qRef = assessment.getCurrentQuestionReference();
		String qCode = qRef != null ? qRef.questionnaireCode() : "CASST_CORE";
		Integer qVersion = qRef != null ? qRef.questionnaireVersion() : 1;

		List<AssessmentResponse> responses = responseRepository
				.findByAssessmentIdAndRecordStatusOrderByAnsweredAtAscRevisionNumberAsc(assessmentId, ResponseRecordStatus.ACTIVE);

		Optional<ScreeningResult> resultOpt = resultRepository.findBySession_Id(assessmentId);
		List<DoctorScreeningReview> reviews = doctorReviewRepository.findBySession_IdOrderByReviewedAtDesc(assessmentId);

		Instant now = Instant.now();
		List<NormalizedModalityOutput> modalities = new ArrayList<>();

		// 1. Modality: Structured Questionnaire
		Map<String, Object> questOutputs = new HashMap<>();
		questOutputs.put("answeredQuestionsCount", responses.size());
		if (resultOpt.isPresent()) {
			ScreeningResult res = resultOpt.get();
			questOutputs.put("score", res.getScore());
			questOutputs.put("interpretation", res.getInterpretation());
			questOutputs.put("scoringVersion", res.getScoringVersion());
			questOutputs.put("clinicalSummary", res.getClinicalSummary());
			questOutputs.put("clinicianReviewStatus", res.getClinicianReviewStatus());
		} else {
			questOutputs.put("status", "IN_PROGRESS");
		}
		modalities.add(new NormalizedModalityOutput(
				"QUESTIONNAIRE",
				"v1.0-deterministic-rules",
				resultOpt.isPresent() ? "COMPLETED" : "IN_PROGRESS",
				questOutputs,
				List.of("Caregiver-reported screening instrument. Algorithmic risk indicator to assist clinical triage; not an autonomous medical diagnosis."),
				resultOpt.map(ScreeningResult::getCompletedAt).orElse(now)));

		// 2. Modality: Conversational Speech-to-Text Audio
		boolean hasAudioResponses = responses.stream()
				.anyMatch(r -> r.getAnswerSource() == AnswerSource.SPEECH_CONFIRMED);
		Map<String, Object> audioOutputs = new HashMap<>();
		audioOutputs.put("transcriptionEngine", "Whisper-STT-v2");
		audioOutputs.put("supportedLanguages", List.of("en", "hi", "hi-Latn"));
		audioOutputs.put("audioInteractionsCaptured", hasAudioResponses);
		audioOutputs.put("audioResponsesCount", responses.stream().filter(r -> r.getAnswerSource() == AnswerSource.SPEECH_CONFIRMED).count());

		modalities.add(new NormalizedModalityOutput(
				"AUDIO_TRANSCRIPTION",
				"whisper-base-multilingual",
				hasAudioResponses ? "COMPLETED" : "NOT_REQUESTED",
				audioOutputs,
				List.of("Speech-to-text transcription only. Does not classify acoustic prosody or vocal markers."),
				now));

		// 3. Modality: Audio Acoustic Biomarker (Documented missing/boundary)
		modalities.add(new NormalizedModalityOutput(
				"AUDIO_BIOMARKER",
				"none-unvalidated",
				"UNAVAILABLE",
				Map.of(),
				List.of("Acoustic vocal biomarker analysis for neurodevelopmental conditions is not clinically validated or deployed in NeuroDetect. Autonomous acoustic diagnostic classification is strictly prohibited."),
				now));

		// 4. Modality: Structured Behavioral Observation
		Map<String, Object> behOutputs = new HashMap<>();
		behOutputs.put("caregiverReportedMarkersCount", responses.size());
		behOutputs.put("doctorReviewsCount", reviews.size());
		if (!reviews.isEmpty()) {
			DoctorScreeningReview latest = reviews.get(0);
			behOutputs.put("latestReviewer", latest.getDoctorName());
			behOutputs.put("latestReviewDecision", latest.getReviewDecision());
			behOutputs.put("clinicalNotes", latest.getClinicalNotes());
		}
		modalities.add(new NormalizedModalityOutput(
				"BEHAVIORAL_OBSERVATION",
				"clinical-intake-v1",
				"COMPLETED",
				behOutputs,
				List.of("Caregiver-reported behavioral markers must be corroborated through direct clinical observation and standardized developmental assessment."),
				now));

		// 5. Modality: Behavioral Video Computer Vision (Documented missing/boundary)
		modalities.add(new NormalizedModalityOutput(
				"BEHAVIORAL_VIDEO",
				"none-unvalidated",
				"UNAVAILABLE",
				Map.of(),
				List.of("Computer vision / video automated behavioral analysis is not deployed or clinically validated. Diagnostic assessment requires in-person clinician examination."),
				now));

		// 6. Modality: CASST Research Model
		modalities.add(new NormalizedModalityOutput(
				"RESEARCH_CASST_MODEL",
				"casst-classifier-2026.1-research",
				"AVAILABLE_FOR_RESEARCH_ONLY",
				Map.of(
						"pipeline", "CASST Tabular Random Forest & Gradient Boosting",
						"purpose", "RESEARCH_EVALUATION_ONLY",
						"clinicalUsePermitted", false
				),
				List.of("Research evaluation model only. Prohibited from clinical diagnostic decision-making pending regulatory governance."),
				now));

		return new MultimodalAssessmentOverview(
				assessment.getId(),
				assessment.getParticipantReference(),
				qCode,
				qVersion,
				assessment.getStatus().name(),
				modalities,
				false, // hasCombinedRiskScore is false (no unvalidated score averaging)
				null,
				"SEPARATE_MODALITY_FINDINGS",
				MultimodalModels.CLINICAL_MULTIMODAL_DISCLAIMER,
				now);
	}

	private void verifySessionAccess(Jwt jwt, UUID patientId) {
		if (jwt == null) {
			return;
		}
		String role = applicationRole(jwt);
		if ("ADMIN".equals(role) || "DOCTOR".equals(role)) {
			return;
		}
		if ("PARENT".equals(role)) {
			List<ChildView> children = identityClient.getParentChildren(jwt.getTokenValue());
			boolean ownsChild = children.stream().anyMatch(c -> c.id().equals(patientId));
			if (!ownsChild) {
				throw new AccessDeniedException("Access denied: You are not authorized for this child's multimodal assessment data.");
			}
			return;
		}
		throw new AccessDeniedException("Access denied: Unauthorized role.");
	}

	private String applicationRole(Jwt jwt) {
		Object realmAccess = jwt.getClaim("realm_access");
		if (!(realmAccess instanceof Map<?, ?> realm) || !(realm.get("roles") instanceof List<?> roles)) {
			throw new AccessDeniedException("Application role missing");
		}
		List<String> appRoles = roles.stream().filter(String.class::isInstance).map(String.class::cast).map(String::toUpperCase)
				.filter(role -> List.of("PARENT", "DOCTOR", "ADMIN").contains(role)).toList();
		if (appRoles.contains("ADMIN")) return "ADMIN";
		if (appRoles.contains("DOCTOR")) return "DOCTOR";
		if (appRoles.contains("PARENT")) return "PARENT";
		throw new AccessDeniedException("Application role missing");
	}
}
