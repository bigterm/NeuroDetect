package in.neurodetect.cases.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import in.neurodetect.cases.client.IdentityAccessClient;
import in.neurodetect.cases.client.IdentityAccessClient.ChildView;
import in.neurodetect.cases.client.IdentityAccessClient.DoctorCaseItem;
import in.neurodetect.cases.domain.CaseRecord;
import in.neurodetect.cases.domain.CaseRepository;
import in.neurodetect.cases.domain.CaseStatus;
import in.neurodetect.cases.domain.CaseStatusHistory;
import in.neurodetect.cases.domain.CaseStatusHistoryRepository;
import in.neurodetect.cases.dto.CaseModels.CaseDetailResponse;
import in.neurodetect.cases.dto.CaseModels.CaseStatusHistoryItem;
import in.neurodetect.cases.dto.CaseModels.CaseSummaryResponse;
import in.neurodetect.cases.dto.CaseModels.CreateCaseRequest;
import in.neurodetect.cases.dto.CaseModels.PagedResult;
import in.neurodetect.cases.dto.CaseModels.UpdateCaseStatusRequest;
import in.neurodetect.cases.exception.ApiException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CaseService {

	private final CaseRepository caseRepository;
	private final CaseStatusHistoryRepository historyRepository;
	private final IdentityAccessClient identityClient;

	public CaseService(
			CaseRepository caseRepository,
			CaseStatusHistoryRepository historyRepository,
			IdentityAccessClient identityClient) {
		this.caseRepository = caseRepository;
		this.historyRepository = historyRepository;
		this.identityClient = identityClient;
	}

	@Transactional
	public CaseRecord createOrGetCase(CreateCaseRequest request, String actor) {
		Optional<CaseRecord> existing = caseRepository.findByAssessmentId(request.assessmentId());
		if (existing.isPresent()) {
			return existing.get();
		}

		UUID caseId = UUID.randomUUID();
		String caseRef = "CASE-" + caseId.toString().substring(0, 8).toUpperCase();
		Instant now = Instant.now();

		CaseRecord record = new CaseRecord(
				caseId,
				caseRef,
				request.assessmentId(),
				request.submissionReference(),
				request.childReference(),
				request.caregiverReference(),
				CaseStatus.SUBMITTED,
				now,
				now);
		record.setAiSummary(
				request.aiPredictedCategory(),
				request.aiConfidence(),
				request.asdRating(),
				request.adhdRating(),
				request.asdAdhdRating(),
				request.normalRating());

		CaseRecord saved = caseRepository.saveAndFlush(record);

		CaseStatusHistory history = new CaseStatusHistory(
				UUID.randomUUID(),
				saved.getId(),
				null,
				CaseStatus.SUBMITTED,
				actor != null ? actor : "SYSTEM",
				"Authoritative assessment submission registered",
				now);
		historyRepository.save(history);

		return saved;
	}

	@Transactional(readOnly = true)
	public List<CaseSummaryResponse> parentCases(Jwt jwt) {
		String token = jwt.getTokenValue();
		List<ChildView> children = identityClient.getParentChildren(token);
		if (children.isEmpty()) {
			return Collections.emptyList();
		}
		Map<UUID, String> childNames = children.stream().collect(Collectors.toMap(ChildView::id, ChildView::displayName, (a, b) -> a));
		List<CaseRecord> records = caseRepository.findByChildReferenceInOrderByCreatedAtDesc(childNames.keySet());
		return records.stream().map(c -> toSummary(c, childNames.get(c.getChildReference()), null)).toList();
	}

	@Transactional(readOnly = true)
	public List<CaseSummaryResponse> doctorCases(Jwt jwt) {
		String token = jwt.getTokenValue();
		List<DoctorCaseItem> assigned = identityClient.getDoctorAssignedCases(token);
		if (assigned.isEmpty()) {
			return Collections.emptyList();
		}
		Map<UUID, String> assignedChildren = assigned.stream()
				.filter(DoctorCaseItem::consentActive)
				.filter(item -> item.childId() != null)
				.collect(Collectors.toMap(DoctorCaseItem::childId, DoctorCaseItem::childName, (a, b) -> a));
		if (assignedChildren.isEmpty()) {
			return Collections.emptyList();
		}
		return caseRepository.findAll().stream()
				.filter(c -> c.getStatus() != CaseStatus.CLOSED)
				.filter(c -> assignedChildren.containsKey(c.getChildReference()))
				.map(c -> toSummary(c, assignedChildren.get(c.getChildReference()), null))
				.toList();
	}

	@Transactional(readOnly = true)
	public PagedResult<CaseSummaryResponse> adminCases(CaseStatus status, String search, int page, int size) {
		int limit = Math.max(1, Math.min(size, 100));
		int pageNum = Math.max(0, page);

		Specification<CaseRecord> spec = (root, query, cb) -> {
			List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
			if (status != null) {
				predicates.add(cb.equal(root.get("status"), status));
			}
			if (search != null && !search.isBlank()) {
				String term = "%" + search.toLowerCase().trim() + "%";
				predicates.add(cb.or(
						cb.like(cb.lower(root.get("caseReference")), term),
						cb.like(cb.lower(root.get("submissionReference")), term)));
			}
			return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
		};

		Page<CaseRecord> paged = caseRepository.findAll(
				spec,
				PageRequest.of(pageNum, limit, Sort.by(Sort.Direction.DESC, "createdAt")));

		List<CaseSummaryResponse> list = paged.getContent().stream()
				.map(c -> toSummary(c, null, null))
				.toList();

		return new PagedResult<>(list, pageNum, limit, paged.getTotalElements(), paged.getTotalPages());
	}

	@Transactional(readOnly = true)
	public CaseDetailResponse caseDetail(Jwt jwt, UUID caseId) {
		CaseRecord record = caseRepository.findById(caseId)
				.orElseThrow(() -> new ApiException("CASE_NOT_FOUND", "The requested case was not found.", HttpStatus.NOT_FOUND));

		verifyAccess(jwt, record);

		List<CaseStatusHistory> history = historyRepository.findByCaseIdOrderByCreatedAtAsc(record.getId());
		List<CaseStatusHistoryItem> historyItems = history.stream().map(this::toHistoryItem).toList();

		return new CaseDetailResponse(
				record.getId(),
				record.getCaseReference(),
				record.getAssessmentId(),
				record.getSubmissionReference(),
				record.getChildReference(),
				record.getCaregiverReference(),
				record.getStatus(),
				record.getCreatedAt(),
				record.getUpdatedAt(),
				record.getVersion(),
				null,
				null,
				historyItems);
	}

	@Transactional(readOnly = true)
	public CaseDetailResponse caseDetailInternal(UUID caseId) {
		CaseRecord record = caseRepository.findById(caseId)
				.orElseThrow(() -> new ApiException("CASE_NOT_FOUND", "The requested case was not found.", HttpStatus.NOT_FOUND));
		List<CaseStatusHistory> history = historyRepository.findByCaseIdOrderByCreatedAtAsc(record.getId());
		List<CaseStatusHistoryItem> historyItems = history.stream().map(this::toHistoryItem).toList();
		return new CaseDetailResponse(
				record.getId(),
				record.getCaseReference(),
				record.getAssessmentId(),
				record.getSubmissionReference(),
				record.getChildReference(),
				record.getCaregiverReference(),
				record.getStatus(),
				record.getCreatedAt(),
				record.getUpdatedAt(),
				record.getVersion(),
				null,
				null,
				historyItems);
	}

	@Transactional(readOnly = true)
	public CaseDetailResponse caseDetailByAssessmentInternal(UUID assessmentId) {
		CaseRecord record = caseRepository.findByAssessmentId(assessmentId)
				.orElseThrow(() -> new ApiException("CASE_NOT_FOUND", "The requested case was not found.", HttpStatus.NOT_FOUND));
		List<CaseStatusHistory> history = historyRepository.findByCaseIdOrderByCreatedAtAsc(record.getId());
		List<CaseStatusHistoryItem> historyItems = history.stream().map(this::toHistoryItem).toList();
		return new CaseDetailResponse(
				record.getId(),
				record.getCaseReference(),
				record.getAssessmentId(),
				record.getSubmissionReference(),
				record.getChildReference(),
				record.getCaregiverReference(),
				record.getStatus(),
				record.getCreatedAt(),
				record.getUpdatedAt(),
				record.getVersion(),
				null,
				null,
				historyItems);
	}

	@Transactional(readOnly = true)
	public List<CaseStatusHistoryItem> caseHistory(Jwt jwt, UUID caseId) {
		CaseRecord record = caseRepository.findById(caseId)
				.orElseThrow(() -> new ApiException("CASE_NOT_FOUND", "The requested case was not found.", HttpStatus.NOT_FOUND));

		verifyAccess(jwt, record);
		return historyRepository.findByCaseIdOrderByCreatedAtAsc(record.getId()).stream().map(this::toHistoryItem).toList();
	}

	@Transactional
	public CaseDetailResponse adminUpdateStatus(Jwt jwt, UUID caseId, UpdateCaseStatusRequest request) {
		CaseRecord record = caseRepository.findById(caseId)
				.orElseThrow(() -> new ApiException("CASE_NOT_FOUND", "The requested case was not found.", HttpStatus.NOT_FOUND));

		CaseStatus previousStatus = record.getStatus();
		CaseStatus targetStatus = request.newStatus();

		if (!previousStatus.canTransitionTo(targetStatus)) {
			throw new ApiException(
					"INVALID_STATUS_TRANSITION",
					"Cannot transition case from " + previousStatus + " to " + targetStatus,
					HttpStatus.CONFLICT);
		}

		Instant now = Instant.now();
		record.updateStatus(targetStatus, now);
		caseRepository.saveAndFlush(record);

		CaseStatusHistory history = new CaseStatusHistory(
				UUID.randomUUID(),
				record.getId(),
				previousStatus,
				targetStatus,
				jwt.getSubject(),
				request.reason(),
				now);
		historyRepository.save(history);

		return caseDetail(jwt, caseId);
	}

	private void verifyAccess(Jwt jwt, CaseRecord record) {
		String role = applicationRole(jwt);
		if ("ADMIN".equals(role)) {
			return;
		}
		if ("PARENT".equals(role)) {
			List<ChildView> children = identityClient.getParentChildren(jwt.getTokenValue());
			boolean ownsChild = children.stream().anyMatch(c -> c.id().equals(record.getChildReference()));
			if (!ownsChild) {
				throw new AccessDeniedException("Access denied: You are not authorized for this child's case.");
			}
			return;
		}
		if ("DOCTOR".equals(role)) {
			List<DoctorCaseItem> assigned = identityClient.getDoctorAssignedCases(jwt.getTokenValue());
			boolean isAssigned = assigned.stream().anyMatch(item ->
					item.consentActive() && record.getChildReference().equals(item.childId()));
			if (!isAssigned) {
				throw new AccessDeniedException("Access denied: You are not assigned to this case.");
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

	private CaseSummaryResponse toSummary(CaseRecord record, String childName, String docName) {
		return new CaseSummaryResponse(
				record.getId(),
				record.getCaseReference(),
				record.getAssessmentId(),
				record.getSubmissionReference(),
				record.getChildReference(),
				record.getCaregiverReference(),
				record.getStatus(),
				record.getCreatedAt(),
				record.getUpdatedAt(),
				childName,
				docName,
				record.getAiPredictedCategory(),
				record.getAiConfidence(),
				record.getAsdRating(),
				record.getAdhdRating(),
				record.getAsdAdhdRating(),
				record.getNormalRating());
	}

	private CaseStatusHistoryItem toHistoryItem(CaseStatusHistory h) {
		return new CaseStatusHistoryItem(
				h.getId(),
				h.getCaseId(),
				h.getPreviousStatus(),
				h.getNewStatus(),
				h.getActorReference(),
				h.getReason(),
				h.getCreatedAt());
	}
}
