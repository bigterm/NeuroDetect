package in.neurodetect.report.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<ReportRecord, UUID> {

	Optional<ReportRecord> findByAssessmentIdAndReportTypeAndReportVersion(
			UUID assessmentId, ReportType reportType, int reportVersion);

	List<ReportRecord> findByCaseIdOrderByCreatedAtDesc(UUID caseId);

	List<ReportRecord> findTop100ByOrderByCreatedAtDesc();

	Optional<ReportRecord> findByReportReference(String reportReference);
}
