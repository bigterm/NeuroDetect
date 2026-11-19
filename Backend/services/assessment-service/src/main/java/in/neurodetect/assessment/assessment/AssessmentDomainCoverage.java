package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.UUID;

import in.neurodetect.assessment.routing.DomainCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "assessment_domain_coverage")
public class AssessmentDomainCoverage {

	@Id
	private UUID id;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Enumerated(EnumType.STRING)
	@Column(name = "domain_code", nullable = false, length = 80)
	private DomainCode domainCode;

	@Enumerated(EnumType.STRING)
	@Column(name = "coverage_status", nullable = false, length = 30)
	private DomainCoverageStatus coverageStatus;

	@Column(name = "resolved_question_count", nullable = false)
	private int resolvedQuestionCount;

	@Column(name = "applicable_question_count", nullable = false)
	private int applicableQuestionCount;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected AssessmentDomainCoverage() {
	}

	public static AssessmentDomainCoverage create(UUID assessmentId, DomainCode domainCode) {
		AssessmentDomainCoverage coverage = new AssessmentDomainCoverage();
		coverage.id = UUID.randomUUID();
		coverage.assessmentId = assessmentId;
		coverage.domainCode = domainCode;
		coverage.coverageStatus = DomainCoverageStatus.NOT_ASSESSED;
		coverage.resolvedQuestionCount = 0;
		coverage.applicableQuestionCount = 0;
		coverage.updatedAt = Instant.now();
		return coverage;
	}

	public void update(DomainCoverageStatus status, int resolved, int applicable, Instant time) {
		this.coverageStatus = status;
		this.resolvedQuestionCount = resolved;
		this.applicableQuestionCount = applicable;
		this.updatedAt = time;
	}

	public UUID getId() {
		return id;
	}

	public UUID getAssessmentId() {
		return assessmentId;
	}

	public DomainCode getDomainCode() {
		return domainCode;
	}

	public DomainCoverageStatus getCoverageStatus() {
		return coverageStatus;
	}

	public int getResolvedQuestionCount() {
		return resolvedQuestionCount;
	}

	public int getApplicableQuestionCount() {
		return applicableQuestionCount;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
