package in.neurodetect.report;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.report.domain.ReportStatus;
import in.neurodetect.report.domain.ReportType;
import in.neurodetect.report.dto.ReportModels.GenerateReportRequest;
import in.neurodetect.report.dto.ReportModels.ReportSummaryResponse;
import in.neurodetect.report.service.ReportService;
import in.neurodetect.report.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class ReportApiIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockitoBean
	private ReportService reportService;

	private final UUID reportId = UUID.randomUUID();
	private final UUID caseId = UUID.randomUUID();
	private final UUID assessmentId = UUID.randomUUID();

	@Test
	void generateReportEndpointReturnsCreated() throws Exception {
		ReportSummaryResponse summary = new ReportSummaryResponse(
				reportId,
				"REP-12345678",
				caseId,
				"CASE-001",
				assessmentId,
				"SUBMISSION-SHA-1",
				ReportType.UNREVIEWED_ASSESSMENT_SUMMARY,
				1,
				ReportStatus.AVAILABLE,
				45000L,
				Instant.now(),
				Instant.now(),
				null);

		Mockito.when(reportService.requestReportGeneration(any(Jwt.class), any(GenerateReportRequest.class)))
				.thenReturn(summary);

		GenerateReportRequest req = new GenerateReportRequest(caseId, assessmentId, ReportType.UNREVIEWED_ASSESSMENT_SUMMARY, "en");

		mockMvc.perform(post("/api/v1/reports")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PARENT")))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(req)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(reportId.toString()))
				.andExpect(jsonPath("$.reportReference").value("REP-12345678"))
				.andExpect(jsonPath("$.status").value("AVAILABLE"));
	}

	@Test
	void downloadEndpointReturnsPdfResourceWithHeaders() throws Exception {
		ReportSummaryResponse summary = new ReportSummaryResponse(
				reportId,
				"REP-12345678",
				caseId,
				"CASE-001",
				assessmentId,
				"SUBMISSION-SHA-1",
				ReportType.UNREVIEWED_ASSESSMENT_SUMMARY,
				1,
				ReportStatus.AVAILABLE,
				45000L,
				Instant.now(),
				Instant.now(),
				null);

		byte[] pdfBytes = "%PDF-1.4\nSynthetic test pdf bytes".getBytes();
		ByteArrayResource resource = new ByteArrayResource(pdfBytes);

		Mockito.when(reportService.getReport(any(Jwt.class), eq(reportId))).thenReturn(summary);
		Mockito.when(reportService.downloadReport(any(Jwt.class), eq(reportId))).thenReturn(resource);

		mockMvc.perform(get("/api/v1/reports/{id}/download", reportId)
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PARENT"))))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/pdf"))
				.andExpect(header().string("Content-Disposition", "inline; filename=\"NeuroDetect-Summary-REP-12345678.pdf\""))
				.andExpect(header().string("Cache-Control", "private, no-store, max-age=0"));
	}

	@Test
	void listCaseReportsReturnsList() throws Exception {
		ReportSummaryResponse summary = new ReportSummaryResponse(
				reportId,
				"REP-12345678",
				caseId,
				"CASE-001",
				assessmentId,
				"SUBMISSION-SHA-1",
				ReportType.UNREVIEWED_ASSESSMENT_SUMMARY,
				1,
				ReportStatus.AVAILABLE,
				45000L,
				Instant.now(),
				Instant.now(),
				null);

		Mockito.when(reportService.getCaseReports(any(Jwt.class), eq(caseId))).thenReturn(List.of(summary));

		mockMvc.perform(get("/api/v1/cases/{caseId}/reports", caseId)
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DOCTOR"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(reportId.toString()))
				.andExpect(jsonPath("$[0].caseReference").value("CASE-001"));
	}
}
