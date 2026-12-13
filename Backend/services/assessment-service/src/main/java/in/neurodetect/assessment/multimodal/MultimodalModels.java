package in.neurodetect.assessment.multimodal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MultimodalModels {

	public static final String CLINICAL_MULTIMODAL_DISCLAIMER =
			"NeuroDetect aggregates findings across distinct assessment modalities (structured questionnaires, "
			+ "conversational audio transcriptions, and clinical observations). No automated multimodal diagnostic "
			+ "score is computed; findings are presented as individual evidence streams for qualified clinical evaluation.";

	public record NormalizedModalityOutput(
			String modality,
			String modelVersion,
			String status, // COMPLETED, NOT_APPLICABLE, UNAVAILABLE, FAILED
			Map<String, Object> outputs,
			List<String> limitations,
			Instant processedAt) {}

	public record MultimodalAssessmentOverview(
			UUID assessmentId,
			UUID patientId,
			String questionnaireCode,
			Integer questionnaireVersion,
			String assessmentStatus,
			List<NormalizedModalityOutput> modalities,
			boolean hasCombinedRiskScore,
			BigDecimal combinedRiskScore,
			String combinedInterpretation,
			String clinicalDisclaimer,
			Instant generatedAt) {}
}
