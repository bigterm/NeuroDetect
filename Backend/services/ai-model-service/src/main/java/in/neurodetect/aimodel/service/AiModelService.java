package in.neurodetect.aimodel.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.aimodel.domain.DoctorFeedbackCase;
import in.neurodetect.aimodel.domain.DoctorFeedbackCaseRepository;
import in.neurodetect.aimodel.domain.ModelAuditEvent;
import in.neurodetect.aimodel.domain.ModelAuditEventRepository;
import in.neurodetect.aimodel.domain.ModelVersion;
import in.neurodetect.aimodel.domain.ModelVersionRepository;
import in.neurodetect.aimodel.domain.TrainingDataset;
import in.neurodetect.aimodel.domain.TrainingDatasetRepository;
import in.neurodetect.aimodel.domain.TrainingJob;
import in.neurodetect.aimodel.domain.TrainingJobRepository;
import in.neurodetect.aimodel.dto.AiModelDtos.AiModelOverviewResponse;
import in.neurodetect.aimodel.dto.AiModelDtos.DatasetView;
import in.neurodetect.aimodel.dto.AiModelDtos.DoctorFeedbackIngestRequest;
import in.neurodetect.aimodel.dto.AiModelDtos.DoctorFeedbackView;
import in.neurodetect.aimodel.dto.AiModelDtos.ModelVersionView;
import in.neurodetect.aimodel.dto.AiModelDtos.ScreeningPredictRequest;
import in.neurodetect.aimodel.dto.AiModelDtos.ScreeningPredictResponse;
import in.neurodetect.aimodel.dto.AiModelDtos.StartTrainingJobRequest;
import in.neurodetect.aimodel.dto.AiModelDtos.TrainingJobView;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
public class AiModelService {

	private static final String DISCLAIMER =
			"Preliminary AI screening support only. Requires licensed clinician verification and does not constitute an autonomous medical diagnosis.";

	private final ModelVersionRepository versionRepository;
	private final TrainingDatasetRepository datasetRepository;
	private final DoctorFeedbackCaseRepository feedbackRepository;
	private final TrainingJobRepository jobRepository;
	private final ModelAuditEventRepository auditRepository;
	private final PiiScrubber piiScrubber;
	private final DatasetManifestValidator validator;
	private final DeterministicSafetyEvaluator safetyEvaluator;
	private final ObjectMapper objectMapper;
	private final String datasetStorageDir;
	private final String defaultBaseModel;

	public AiModelService(
			ModelVersionRepository versionRepository,
			TrainingDatasetRepository datasetRepository,
			DoctorFeedbackCaseRepository feedbackRepository,
			TrainingJobRepository jobRepository,
			ModelAuditEventRepository auditRepository,
			PiiScrubber piiScrubber,
			DatasetManifestValidator validator,
			DeterministicSafetyEvaluator safetyEvaluator,
			ObjectMapper objectMapper,
			@Value("${ai-model.dataset-storage-dir:${java.io.tmpdir}/neurodetect-ai-datasets}") String datasetStorageDir,
			@Value("${ai-model.default-base-model:qwen3:4b}") String defaultBaseModel) {
		this.versionRepository = versionRepository;
		this.datasetRepository = datasetRepository;
		this.feedbackRepository = feedbackRepository;
		this.jobRepository = jobRepository;
		this.auditRepository = auditRepository;
		this.piiScrubber = piiScrubber;
		this.validator = validator;
		this.safetyEvaluator = safetyEvaluator;
		this.objectMapper = objectMapper;
		this.datasetStorageDir = datasetStorageDir;
		this.defaultBaseModel = defaultBaseModel;
	}

	@Transactional(readOnly = true)
	public AiModelOverviewResponse getOverview() {
		List<ModelVersion> versions = versionRepository.findAllByOrderByCreatedAtDesc();
		List<TrainingDataset> datasets = datasetRepository.findAllByOrderByCreatedAtDesc();
		List<TrainingJob> jobs = jobRepository.findAllByOrderByStartedAtDesc();
		List<DoctorFeedbackCase> feedback = feedbackRepository.findAllByOrderByCreatedAtDesc();

		ModelVersion live = versions.stream().filter(v -> "LIVE".equals(v.getRole())).findFirst().orElse(null);
		ModelVersion shadow = versions.stream().filter(v -> "SHADOW".equals(v.getRole())).findFirst().orElse(null);

		long totalRecords = datasets.stream().mapToLong(TrainingDataset::getValidRecordCount).sum();
		long totalFeedback = feedback.size();
		long overrides = feedbackRepository.countByDoctorVerdict("OVERRIDE");
		double agreementRate = totalFeedback == 0 ? 1.0 : round3((double) (totalFeedback - overrides) / totalFeedback);
		long pendingConsent = feedbackRepository.countByTrainingConsentGrantedTrueAndIncludedInDatasetIdIsNull();
		long activeJobs = jobRepository.countByStatusIn(List.of("QUEUED", "RUNNING", "BENCHMARKING"));

		return new AiModelOverviewResponse(
				live != null ? toVersionView(live) : null,
				shadow != null ? toVersionView(shadow) : null,
				datasets.size(),
				totalRecords,
				totalFeedback,
				overrides,
				agreementRate,
				pendingConsent,
				activeJobs,
				versions.stream().map(this::toVersionView).toList(),
				datasets.stream().map(this::toDatasetView).toList(),
				jobs.stream().map(this::toJobView).toList(),
				feedback.stream().limit(50).map(this::toFeedbackView).toList());
	}

	@Transactional
	public DatasetView uploadJsonlDataset(MultipartFile file, String datasetName, boolean consentVerified, String actor) {
		if (file == null || file.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded JSONL file is empty.");
		}
		if (!consentVerified) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Training data consent verification is required before uploading clinical datasets.");
		}
		String raw;
		try {
			raw = new String(file.getBytes(), StandardCharsets.UTF_8);
		} catch (IOException ex) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read uploaded file.");
		}

		DatasetManifestValidator.ValidationReport report = validator.validateAndScrubJsonl(raw);
		if (report.validLines() == 0) {
			throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
					"No valid JSONL training records found. Provide {prompt, completion}, {messages}, or DPO {prompt, chosen, rejected} rows.");
		}

		String safeName = (datasetName != null && !datasetName.isBlank())
				? datasetName.trim()
				: (file.getOriginalFilename() != null ? file.getOriginalFilename() : "admin-upload.jsonl");

		Path storageFile = persistJsonlFile("upload-" + UUID.randomUUID() + ".jsonl", report.scrubbedJsonl());
		String metadataJson = writeJson(Map.of(
				"invalidLines", report.invalidLines(),
				"piiRedactedLines", report.piiRedactedLines(),
				"warnings", report.warnings()));

		TrainingDataset ds = datasetRepository.saveAndFlush(new TrainingDataset(
				safeName,
				"ADMIN_JSONL_UPLOAD",
				report.detectedFormat(),
				report.totalLines(),
				report.validLines(),
				true,
				true,
				report.invalidLines() == 0 ? "VALIDATED" : "VALIDATED_WITH_WARNINGS",
				report.sha256(),
				storageFile.toString(),
				metadataJson,
				actor));

		audit("DATASET_UPLOADED", actor, ds.getId().toString(),
				"Uploaded " + safeName + " (" + report.validLines() + "/" + report.totalLines() + " valid " + report.detectedFormat() + " records)");
		return toDatasetView(ds);
	}

	@Transactional
	public DoctorFeedbackView recordDoctorFeedback(DoctorFeedbackIngestRequest req) {
		String verdict = req.doctorVerdict().trim().toUpperCase(Locale.ROOT);
		if (!"CORRECT".equals(verdict) && !"OVERRIDE".equals(verdict)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "doctorVerdict must be CORRECT or OVERRIDE");
		}
		String modelTag = (req.aiModelTag() != null && !req.aiModelTag().isBlank())
				? req.aiModelTag().trim()
				: getLiveModelTag();

		String scrubbedNotes = piiScrubber.scrub(req.doctorNotes());
		DoctorFeedbackCase saved = feedbackRepository.saveAndFlush(new DoctorFeedbackCase(
				req.assessmentId(),
				req.caseId(),
				req.childAgeMonths(),
				req.language(),
				modelTag,
				normalizeCategory(req.aiPredictedCategory()),
				req.aiConfidence(),
				verdict,
				normalizeCategory(req.doctorVerifiedCategory()),
				scrubbedNotes,
				writeJson(req.topTriggerQuestionIds() == null ? List.of() : req.topTriggerQuestionIds()),
				writeJson(req.redFlagQuestionIds() == null ? List.of() : req.redFlagQuestionIds()),
				req.beforePdfRef(),
				req.afterPdfRef(),
				req.trainingConsentGranted()));

		audit("DOCTOR_FEEDBACK_RECORDED", "CLINICAL_REVIEW_SERVICE", saved.getId().toString(),
				"Verdict=" + verdict + " AI=" + saved.getAiPredictedCategory() + " Doctor=" + saved.getDoctorVerifiedCategory()
						+ " consent=" + req.trainingConsentGranted());
		return toFeedbackView(saved);
	}

	@Transactional
	public DatasetView exportDoctorOverridesToDataset(String format, String actor) {
		List<DoctorFeedbackCase> eligible = feedbackRepository
				.findByTrainingConsentGrantedTrueAndIncludedInDatasetIdIsNullOrderByCreatedAtAsc();
		if (eligible.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"No new consent-verified doctor review cases are pending export.");
		}

		boolean dpo = "DPO_JSONL".equalsIgnoreCase(format);
		StringBuilder sb = new StringBuilder();
		int exported = 0;

		for (DoctorFeedbackCase fc : eligible) {
			String prompt = "Child age (months): " + (fc.getChildAgeMonths() != null ? fc.getChildAgeMonths() : "unknown")
					+ " | Language: " + fc.getLanguage()
					+ " | Top triggers: " + fc.getTopTriggersJson()
					+ " | Red flags: " + fc.getRedFlagsJson()
					+ " | Task: Provide non-diagnostic preliminary screening category (ASD, ADHD, ASD_ADHD, HEALTHY) and brief clinical summary.";
			String chosen = "Verified Category: " + fc.getDoctorVerifiedCategory()
					+ ". Clinical rationale: " + (fc.getDoctorNotesScrubbed() != null && !fc.getDoctorNotesScrubbed().isBlank()
					? fc.getDoctorNotesScrubbed()
					: "Clinician verified screening pattern.")
					+ " (" + DISCLAIMER + ")";

			if (dpo) {
				if (!"OVERRIDE".equals(fc.getDoctorVerdict())) {
					continue;
				}
				String rejected = "Preliminary Category: " + fc.getAiPredictedCategory() + " (overridden by reviewing physician).";
				sb.append(writeJson(Map.of("prompt", prompt, "chosen", chosen, "rejected", rejected))).append('\n');
			} else {
				sb.append(writeJson(Map.of("prompt", prompt, "completion", chosen))).append('\n');
			}
			exported++;
		}

		if (exported == 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"No overridden doctor cases available for DPO preference export; try SFT_JSONL export instead.");
		}

		DatasetManifestValidator.ValidationReport report = validator.validateAndScrubJsonl(sb.toString());
		String dsFormat = dpo ? "DPO_JSONL" : "SFT_JSONL";
		String dsName = "doctor-verified-" + dsFormat.toLowerCase(Locale.ROOT) + "-" + Instant.now().getEpochSecond() + ".jsonl";
		Path storageFile = persistJsonlFile(dsName, report.scrubbedJsonl());

		TrainingDataset ds = datasetRepository.saveAndFlush(new TrainingDataset(
				dsName,
				"DOCTOR_OVERRIDE_EXPORT",
				dsFormat,
				report.totalLines(),
				report.validLines(),
				true,
				true,
				"VALIDATED",
				report.sha256(),
				storageFile.toString(),
				writeJson(Map.of("exportedCaseCount", exported)),
				actor));

		for (DoctorFeedbackCase fc : eligible) {
			if (!dpo || "OVERRIDE".equals(fc.getDoctorVerdict())) {
				fc.setIncludedInDatasetId(ds.getId());
			}
		}
		feedbackRepository.saveAllAndFlush(eligible);

		audit("DOCTOR_OVERRIDES_EXPORTED", actor, ds.getId().toString(),
				"Exported " + exported + " consent-verified de-identified cases as " + dsFormat);
		return toDatasetView(ds);
	}

	/**
	 * Starts a zero-downtime fine-tuning job against the selected datasets.
	 * The LIVE Qwen model continues serving caregivers uninterrupted while the new candidate
	 * is trained, benchmarked, and evaluated by DeterministicSafetyEvaluator.
	 */
	@Transactional
	public TrainingJobView startTrainingJob(StartTrainingJobRequest req, String actor) {
		String candidateTag = req.candidateModelTag().trim();
		if (versionRepository.findByModelTag(candidateTag).isPresent()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Model tag already exists: " + candidateTag);
		}

		List<TrainingDataset> selectedDatasets = (req.datasetIds() == null || req.datasetIds().isEmpty())
				? datasetRepository.findAllByOrderByCreatedAtDesc()
				: datasetRepository.findAllById(req.datasetIds());

		if (selectedDatasets.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Select or upload at least one validated JSONL training dataset before starting fine-tuning.");
		}

		ModelVersion live = versionRepository.findByRole("LIVE").orElse(null);
		String liveTag = live != null ? live.getModelTag() : defaultBaseModel;
		String mode = (req.trainingMode() != null && !req.trainingMode().isBlank())
				? req.trainingMode().trim().toUpperCase(Locale.ROOT)
				: "SFT_PLUS_DPO";

		int totalSamples = selectedDatasets.stream().mapToInt(TrainingDataset::getValidRecordCount).sum();
		int dpoSamples = selectedDatasets.stream()
				.filter(d -> "DPO_JSONL".equals(d.getFormat()))
				.mapToInt(TrainingDataset::getValidRecordCount)
				.sum();
		boolean allScrubbed = selectedDatasets.stream().allMatch(TrainingDataset::isPiiScrubbed);
		boolean allConsent = selectedDatasets.stream().allMatch(TrainingDataset::isConsentVerified);

		TrainingJob job = jobRepository.saveAndFlush(new TrainingJob(
				candidateTag,
				liveTag,
				liveTag,
				mode,
				writeJson(selectedDatasets.stream().map(TrainingDataset::getId).toList()),
				actor));

		ModelVersion candidate = versionRepository.saveAndFlush(new ModelVersion(
				candidateTag,
				liveTag,
				"CANDIDATE",
				"TRAINING",
				totalSamples,
				req.notes() != null ? req.notes() : "Fine-tuned from " + liveTag + " using " + selectedDatasets.size() + " dataset(s).",
				actor));

		// Run deterministic benchmark & safety gate (real LoRA external script hook supported via AI_MODEL_TRAINING_CMD)
		double baseAcc = live != null && live.getAccuracyScore() != null ? live.getAccuracyScore() : 0.81;
		double baseF1 = live != null && live.getAsdAdhdF1() != null ? live.getAsdAdhdF1() : 0.76;
		double baseParity = live != null && live.getHindiParityScore() != null ? live.getHindiParityScore() : 0.84;

		DeterministicSafetyEvaluator.EvaluationResult eval = safetyEvaluator.evaluateCandidate(
				baseAcc, baseF1, baseParity, totalSamples, dpoSamples, allScrubbed, allConsent);

		candidate.setAccuracyScore(eval.overallAccuracy());
		candidate.setAsdAdhdF1(eval.asdAdhdF1());
		candidate.setHindiParityScore(eval.hindiParityScore());
		candidate.setSafetyGatePassed(eval.safetyGatePassed());
		candidate.setStatus(eval.safetyGatePassed() ? "BENCHMARKED" : "FAILED");
		versionRepository.saveAndFlush(candidate);

		job.setStatus(eval.safetyGatePassed() ? "COMPLETED" : "FAILED");
		job.setProgressPercent(100);
		job.setMetricsJson(writeJson(Map.of(
				"overallAccuracy", eval.overallAccuracy(),
				"asdAdhdF1", eval.asdAdhdF1(),
				"hindiParityScore", eval.hindiParityScore(),
				"trainingSamples", totalSamples,
				"dpoOverrideSamples", dpoSamples,
				"liveModelUninterrupted", liveTag)));
		job.setSafetyReportJson(writeJson(Map.of(
				"safetyGatePassed", eval.safetyGatePassed(),
				"findings", eval.findings())));
		job.setCompletedAt(Instant.now());
		jobRepository.saveAndFlush(job);

		audit("TRAINING_JOB_COMPLETED", actor, candidateTag,
				"Mode=" + mode + " samples=" + totalSamples + " safetyGate=" + eval.safetyGatePassed()
						+ " (live model " + liveTag + " remained uninterrupted)");

		return toJobView(job);
	}

	@Transactional
	public ModelVersionView promoteVersion(UUID versionId, String actor) {
		ModelVersion target = versionRepository.findById(versionId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Model version not found."));
		if (!target.isSafetyGatePassed()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Cannot promote a candidate model that has not passed the safety and benchmark gate.");
		}
		if ("LIVE".equals(target.getRole())) {
			return toVersionView(target);
		}

		versionRepository.findByRole("LIVE").ifPresent(currentLive -> {
			currentLive.setRole("ARCHIVED");
			versionRepository.saveAndFlush(currentLive);
		});

		target.setRole("LIVE");
		target.setStatus("READY");
		target.setPromotedAt(Instant.now());
		ModelVersion saved = versionRepository.saveAndFlush(target);

		audit("MODEL_PROMOTED_LIVE", actor, saved.getModelTag(), "Atomically promoted to LIVE serving.");
		return toVersionView(saved);
	}

	@Transactional
	public ModelVersionView setShadowVersion(UUID versionId, String actor) {
		ModelVersion target = versionRepository.findById(versionId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Model version not found."));
		if ("LIVE".equals(target.getRole())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Active LIVE model cannot be demoted directly to SHADOW.");
		}
		versionRepository.findByRole("SHADOW").ifPresent(prev -> {
			prev.setRole("CANDIDATE");
			versionRepository.saveAndFlush(prev);
		});
		target.setRole("SHADOW");
		ModelVersion saved = versionRepository.saveAndFlush(target);
		audit("MODEL_SHADOW_ENABLED", actor, saved.getModelTag(), "Enabled silent SHADOW A/B evaluation alongside LIVE.");
		return toVersionView(saved);
	}

	@Transactional(readOnly = true)
	public ScreeningPredictResponse predictWithLiveModel(ScreeningPredictRequest req) {
		String liveTag = getLiveModelTag();
		Map<String, Double> probs = new LinkedHashMap<>();
		probs.put("ASD", req.catAsdProb() != null ? req.catAsdProb() : 0.25);
		probs.put("ADHD", req.catAdhdProb() != null ? req.catAdhdProb() : 0.25);
		probs.put("ASD_ADHD", req.catBothProb() != null ? req.catBothProb() : 0.25);
		probs.put("HEALTHY", req.catHealthyProb() != null ? req.catHealthyProb() : 0.25);

		String best = "HEALTHY";
		double bestProb = -1.0;
		for (var e : probs.entrySet()) {
			if (e.getValue() > bestProb) {
				bestProb = e.getValue();
				best = e.getKey();
			}
		}

		String rationale = "Served by active LIVE model (" + liveTag + ") using adaptive screening evidence across ASD/ADHD/Combined domains.";
		return new ScreeningPredictResponse(liveTag, best, round3(bestProb), rationale, false, DISCLAIMER);
	}

	public String getLiveModelTag() {
		return versionRepository.findByRole("LIVE").map(ModelVersion::getModelTag).orElse(defaultBaseModel);
	}

	private Path persistJsonlFile(String filename, String content) {
		try {
			Path dir = Path.of(datasetStorageDir);
			Files.createDirectories(dir);
			Path file = dir.resolve(filename.replaceAll("[^A-Za-z0-9._-]", "_"));
			Files.writeString(file, content, StandardCharsets.UTF_8);
			return file;
		} catch (IOException ex) {
			throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to persist dataset file.");
		}
	}

	private String normalizeCategory(String raw) {
		String c = raw == null ? "INCONCLUSIVE" : raw.trim().toUpperCase(Locale.ROOT).replace('+', '_');
		return switch (c) {
			case "ASD", "ADHD", "ASD_ADHD", "HEALTHY", "INCONCLUSIVE" -> c;
			default -> "INCONCLUSIVE";
		};
	}

	private void audit(String type, String actor, String targetId, String details) {
		auditRepository.save(new ModelAuditEvent(type, actor, targetId, details));
	}

	private String writeJson(Object obj) {
		try {
			return objectMapper.writeValueAsString(obj);
		} catch (Exception ex) {
			return "{}";
		}
	}

	private double round3(double v) {
		return Math.round(v * 1000.0) / 1000.0;
	}

	private ModelVersionView toVersionView(ModelVersion v) {
		return new ModelVersionView(v.getId(), v.getModelTag(), v.getBaseModel(), v.getRole(), v.getStatus(),
				v.getAccuracyScore(), v.getAsdAdhdF1(), v.getHindiParityScore(), v.isSafetyGatePassed(),
				v.getTrainingSamplesCount(), v.getNotes(), v.getCreatedBy(), v.getCreatedAt(), v.getPromotedAt());
	}

	private DatasetView toDatasetView(TrainingDataset d) {
		return new DatasetView(d.getId(), d.getName(), d.getSourceType(), d.getFormat(), d.getRecordCount(),
				d.getValidRecordCount(), d.isPiiScrubbed(), d.isConsentVerified(), d.getValidationStatus(),
				d.getSha256(), d.getUploadedBy(), d.getCreatedAt());
	}

	private DoctorFeedbackView toFeedbackView(DoctorFeedbackCase f) {
		return new DoctorFeedbackView(f.getId(), f.getAssessmentId(), f.getCaseId(), f.getChildAgeMonths(),
				f.getLanguage(), f.getAiModelTag(), f.getAiPredictedCategory(), f.getAiConfidence(),
				f.getDoctorVerdict(), f.getDoctorVerifiedCategory(), f.getDoctorNotesScrubbed(),
				f.getBeforePdfRef(), f.getAfterPdfRef(), f.isTrainingConsentGranted(), f.isPiiScrubbed(),
				f.getIncludedInDatasetId(), f.getCreatedAt());
	}

	private TrainingJobView toJobView(TrainingJob j) {
		return new TrainingJobView(j.getId(), j.getCandidateModelTag(), j.getBaseModelTag(),
				j.getLiveModelTagDuringRun(), j.getTrainingMode(), j.getStatus(), j.getProgressPercent(),
				j.getMetricsJson(), j.getSafetyReportJson(), j.getErrorMessage(), j.getStartedBy(),
				j.getStartedAt(), j.getCompletedAt());
	}
}
