package in.neurodetect.report.generator;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class PdfReportGenerator {

	private static final Logger log = LoggerFactory.getLogger(PdfReportGenerator.class);

	// Theme Palette
	private static final Color COLOR_PRIMARY = new Color(18, 63, 67);       // #123F43
	private static final Color COLOR_SECONDARY = new Color(47, 114, 116);   // #2F7274
	private static final Color COLOR_MUTED = new Color(82, 106, 107);       // #526A6B
	private static final Color COLOR_BORDER = new Color(220, 232, 229);     // #DCE8E5
	private static final Color COLOR_BG_LIGHT = new Color(248, 251, 250);   // #F8FBFA
	private static final Color COLOR_ALERT_BG = new Color(255, 251, 235);   // #FFFBEB (Amber-50)
	private static final Color COLOR_ALERT_BORDER = new Color(217, 119, 6); // #D97706 (Amber-600)
	private static final Color COLOR_ALERT_TEXT = new Color(146, 64, 14);   // #92400E (Amber-800)
	private static final Color COLOR_RED_BG = new Color(254, 242, 242);     // #FEF2F2
	private static final Color COLOR_RED_BORDER = new Color(220, 38, 38);   // #DC2626
	private static final Color COLOR_RED_TEXT = new Color(153, 27, 27);     // #991B1B

	private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter
			.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'")
			.withZone(ZoneId.of("UTC"));

	private final BaseFont devanagariBaseFont;
	private final BaseFont standardBaseFont;

	public PdfReportGenerator() {
		BaseFont loadedDevanagari = null;
		try (InputStream is = getClass().getResourceAsStream("/fonts/NotoSansDevanagari-Regular.ttf")) {
			if (is != null) {
				byte[] fontBytes = is.readAllBytes();
				loadedDevanagari = BaseFont.createFont(
						"NotoSansDevanagari.ttf",
						BaseFont.IDENTITY_H,
						BaseFont.EMBEDDED,
						true,
						fontBytes,
						null);
			}
		} catch (Exception ex) {
			log.warn("Could not load embedded Devanagari font: {}", ex.getMessage());
		}
		this.devanagariBaseFont = loadedDevanagari;

		BaseFont loadedStandard = null;
		try {
			loadedStandard = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
		} catch (Exception ex) {
			log.warn("Could not load standard Helvetica font: {}", ex.getMessage());
		}
		this.standardBaseFont = loadedStandard;
	}

	public record QuestionAnswerItem(
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String questionText,
			String answerStatus,
			String normalizedAnswer,
			String originalResponseText) {}

	public record ReportGenerationData(
			String reportReference,
			String caseReference,
			UUID assessmentId,
			String submissionReference,
			String childDisplayName,
			Integer ageMonths,
			String district,
			Integer firstConcernAgeMonths,
			List<String> presentingConcerns,
			Map<String, Integer> questionnaireVersions,
			Instant assessmentCreatedAt,
			Instant submittedAt,
			Instant generatedAt,
			String language,
			List<QuestionAnswerItem> items,
			in.neurodetect.report.domain.ReportType reportType,
			String clinicianReference,
			Instant reviewApprovedAt,
			Instant reviewReleasedAt,
			String clinicianReviewNotes,
			String aiPredictedCategory,
			Double aiConfidence,
			String aiModelVersion,
			String aiRationale,
			Double asdRating,
			Double adhdRating,
			Double asdAdhdRating,
			Double normalRating,
			String doctorVerdict,
			String doctorVerifiedCategory,
			List<String> redFlagQuestionIds,
			List<String> topTriggerQuestionIds,
			List<String> caregiverHomeTips) {

		public ReportGenerationData(
				String reportReference,
				String caseReference,
				UUID assessmentId,
				String submissionReference,
				String childDisplayName,
				Integer ageMonths,
				String district,
				Integer firstConcernAgeMonths,
				List<String> presentingConcerns,
				Map<String, Integer> questionnaireVersions,
				Instant assessmentCreatedAt,
				Instant submittedAt,
				Instant generatedAt,
				String language,
				List<QuestionAnswerItem> items,
				in.neurodetect.report.domain.ReportType reportType,
				String clinicianReference,
				Instant reviewApprovedAt,
				Instant reviewReleasedAt,
				String clinicianReviewNotes,
				String aiPredictedCategory,
				Double aiConfidence,
				String doctorVerdict,
				String doctorVerifiedCategory,
				List<String> redFlagQuestionIds,
				List<String> topTriggerQuestionIds,
				List<String> caregiverHomeTips) {
			this(reportReference, caseReference, assessmentId, submissionReference, childDisplayName,
					ageMonths, district, firstConcernAgeMonths, presentingConcerns, questionnaireVersions,
					assessmentCreatedAt, submittedAt, generatedAt, language, items,
					reportType, clinicianReference, reviewApprovedAt, reviewReleasedAt, clinicianReviewNotes,
					aiPredictedCategory, aiConfidence, null, null, null, null, null, null,
					doctorVerdict, doctorVerifiedCategory, redFlagQuestionIds, topTriggerQuestionIds, caregiverHomeTips);
		}

		public ReportGenerationData(
				String reportReference,
				String caseReference,
				UUID assessmentId,
				String submissionReference,
				String childDisplayName,
				Integer ageMonths,
				String district,
				Integer firstConcernAgeMonths,
				List<String> presentingConcerns,
				Map<String, Integer> questionnaireVersions,
				Instant assessmentCreatedAt,
				Instant submittedAt,
				Instant generatedAt,
				String language,
				List<QuestionAnswerItem> items,
				in.neurodetect.report.domain.ReportType reportType,
				String clinicianReference,
				Instant reviewApprovedAt,
				Instant reviewReleasedAt,
				String clinicianReviewNotes) {
			this(reportReference, caseReference, assessmentId, submissionReference, childDisplayName,
					ageMonths, district, firstConcernAgeMonths, presentingConcerns, questionnaireVersions,
					assessmentCreatedAt, submittedAt, generatedAt, language, items,
					reportType, clinicianReference, reviewApprovedAt, reviewReleasedAt, clinicianReviewNotes,
					null, null, null, null, null, null, null, null,
					null, null, List.of(), List.of(), List.of());
		}

		public ReportGenerationData(
				String reportReference,
				String caseReference,
				UUID assessmentId,
				String submissionReference,
				String childDisplayName,
				Integer ageMonths,
				String district,
				Integer firstConcernAgeMonths,
				List<String> presentingConcerns,
				Map<String, Integer> questionnaireVersions,
				Instant assessmentCreatedAt,
				Instant submittedAt,
				Instant generatedAt,
				String language,
				List<QuestionAnswerItem> items) {
			this(reportReference, caseReference, assessmentId, submissionReference, childDisplayName,
					ageMonths, district, firstConcernAgeMonths, presentingConcerns, questionnaireVersions,
					assessmentCreatedAt, submittedAt, generatedAt, language, items,
					in.neurodetect.report.domain.ReportType.UNREVIEWED_ASSESSMENT_SUMMARY, null, null, null, null,
					null, null, null, null, null, null, null, null,
					null, null, List.of(), List.of(), List.of());
		}
	}

	public byte[] generatePdf(ReportGenerationData data) {
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Document document = new Document(PageSize.A4, 36, 36, 54, 54);

		try {
			PdfWriter writer = PdfWriter.getInstance(document, baos);
			HeaderFooterPageEvent event = new HeaderFooterPageEvent(getFont(Font.NORMAL, 8, COLOR_MUTED));
			writer.setPageEvent(event);

			document.open();

			boolean isReviewed = data.reportType() == in.neurodetect.report.domain.ReportType.CLINICIAN_REVIEWED_REPORT;

			// 1. Title Banner
			Paragraph brandTitle = new Paragraph("NEURODETECT", getFont(Font.BOLD, 10, COLOR_SECONDARY));
			brandTitle.setSpacingAfter(2f);
			document.add(brandTitle);

			String mainTitleText = isReviewed
					? "Clinician-Reviewed Screening Report"
					: "Developmental Screening Summary Report";
			Paragraph reportTitle = new Paragraph(mainTitleText, getFont(Font.BOLD, 18, COLOR_PRIMARY));
			reportTitle.setSpacingAfter(4f);
			document.add(reportTitle);

			String subTitleText = isReviewed
					? "Specialist Clinical Review & Developmental Screening Record"
					: "Preclinical Caregiver-Reported Questionnaire Assessment Record";
			Paragraph reportSub = new Paragraph(subTitleText, getFont(Font.NORMAL, 10, COLOR_MUTED));
			reportSub.setSpacingAfter(12f);
			document.add(reportSub);

			// 2. Prominent Disclaimer Box
			PdfPTable disclaimerTable = new PdfPTable(1);
			disclaimerTable.setWidthPercentage(100f);
			disclaimerTable.setSpacingAfter(14f);

			PdfPCell discCell = new PdfPCell();
			discCell.setBackgroundColor(COLOR_ALERT_BG);
			discCell.setBorderColor(COLOR_ALERT_BORDER);
			discCell.setBorderWidth(1f);
			discCell.setPadding(8f);

			String headerText = isReviewed
					? "CLINICIAN-REVIEWED SCREENING REPORT — CLINICAL GOVERNANCE NOTICE"
					: "CRITICAL PRECLINICAL DISCLAIMER — PLEASE READ CAREFULLY";
			Paragraph discHeader = new Paragraph(headerText, getFont(Font.BOLD, 9, COLOR_ALERT_TEXT));
			discHeader.setSpacingAfter(2f);
			discCell.addElement(discHeader);

			String noticeBody = isReviewed
					? "Clinician-verified developmental screening summary. This review has been completed and verified by an authorized clinician based on caregiver-reported questionnaire data and clinical observation. It is an initial developmental screening assessment and does not replace a comprehensive multi-disciplinary diagnostic evaluation."
					: "Caregiver-reported questionnaire summary. Not a medical diagnosis or clinician-reviewed report. "
							+ "This document summarizes standardized responses submitted by the caregiver for review by authorized specialists. "
							+ "It does not constitute a diagnostic determination, medical prescription, or clinical evaluation.";
			Paragraph discText = new Paragraph(noticeBody, getFont(Font.NORMAL, 8.5f, COLOR_ALERT_TEXT));
			discCell.addElement(discText);
			disclaimerTable.addCell(discCell);
			document.add(disclaimerTable);

			// 2b. Urgent Clinical Red-Flag Banner (seizures, regression, safety risks)
			if (data.redFlagQuestionIds() != null && !data.redFlagQuestionIds().isEmpty()) {
				PdfPTable redTable = new PdfPTable(1);
				redTable.setWidthPercentage(100f);
				redTable.setSpacingAfter(12f);
				PdfPCell redCell = new PdfPCell();
				redCell.setBackgroundColor(COLOR_RED_BG);
				redCell.setBorderColor(COLOR_RED_BORDER);
				redCell.setBorderWidth(1.2f);
				redCell.setPadding(8f);
				Paragraph redHdr = new Paragraph("URGENT CLINICAL RED-FLAG INDICATORS (" + data.redFlagQuestionIds().size() + ")",
						getFont(Font.BOLD, 9.5f, COLOR_RED_TEXT));
				redHdr.setSpacingAfter(2f);
				redCell.addElement(redHdr);
				redCell.addElement(new Paragraph(
						"Priority clinician attention advised. Caregiver flagged safety or developmental regression items: "
								+ String.join(", ", data.redFlagQuestionIds()),
						getFont(Font.NORMAL, 8.5f, COLOR_RED_TEXT)));
				redTable.addCell(redCell);
				document.add(redTable);
			}

			// 2c. Preliminary AI Screening & Doctor Verification Summary + 0-10 Category Ratings
			if (data.aiPredictedCategory() != null && !data.aiPredictedCategory().isBlank()) {
				Paragraph aiHeading = new Paragraph("AI Model Screening Evaluation & Category Ratings (0 - 10 Scale)", getFont(Font.BOLD, 12, COLOR_PRIMARY));
				aiHeading.setSpacingAfter(6f);
				document.add(aiHeading);

				PdfPTable aiTable = new PdfPTable(4);
				aiTable.setWidthPercentage(100f);
				aiTable.setWidths(new float[] { 24f, 26f, 24f, 26f });
				aiTable.setSpacingAfter(8f);
				String confText = data.aiConfidence() != null ? Math.round(data.aiConfidence() * 100.0) + "%" : "—";
				String predLabel = data.aiPredictedCategory().replace("_", " + ");
				String verdictLabel = data.doctorVerdict() != null
						? ("CORRECT".equalsIgnoreCase(data.doctorVerdict()) ? "Clinician Agreed" : "Clinician Overridden")
						: "Pending Clinician Review";
				addMetaRow(aiTable, "AI Screening Signal:", predLabel + " (" + confText + ")",
						"Clinician Verdict:", verdictLabel);
				addMetaRow(aiTable, "AI Model:", data.aiModelVersion() != null ? data.aiModelVersion() : "NeuroAI Adaptive Engine",
						"Verified Category:", data.doctorVerifiedCategory() != null && !data.doctorVerifiedCategory().isBlank()
								? data.doctorVerifiedCategory().replace("_", " + ") : "Awaiting Clinician Sign-off");
				document.add(aiTable);

				if (data.asdRating() != null || data.adhdRating() != null || data.asdAdhdRating() != null || data.normalRating() != null) {
					PdfPTable ratingsTable = new PdfPTable(3);
					ratingsTable.setWidthPercentage(100f);
					ratingsTable.setWidths(new float[] { 34f, 20f, 46f });
					ratingsTable.setSpacingAfter(8f);
					ratingsTable.addCell(createHeaderCell("Screening Category"));
					ratingsTable.addCell(createHeaderCell("Rating (0 - 10)"));
					ratingsTable.addCell(createHeaderCell("Signal Scale"));
					addRatingRow(ratingsTable, "ASD (Autism Spectrum)", data.asdRating(), false);
					addRatingRow(ratingsTable, "ADHD (Attention / Hyperactivity)", data.adhdRating(), true);
					addRatingRow(ratingsTable, "ASD + ADHD (Combined Overlap)", data.asdAdhdRating(), false);
					addRatingRow(ratingsTable, "Normal / Typical Development", data.normalRating(), true);
					document.add(ratingsTable);
				}

				if (data.aiRationale() != null && !data.aiRationale().isBlank()) {
					Paragraph rationale = new Paragraph("AI Screening Rationale: " + data.aiRationale(), getFont(Font.ITALIC, 8.5f, COLOR_MUTED));
					rationale.setSpacingAfter(12f);
					document.add(rationale);
				}
			}

			// 2d. Doctor-Approved Caregiver Home Support Tips (when present on reviewed reports)
			if (isReviewed && data.caregiverHomeTips() != null && !data.caregiverHomeTips().isEmpty()) {
				PdfPTable tipsTable = new PdfPTable(1);
				tipsTable.setWidthPercentage(100f);
				tipsTable.setSpacingAfter(12f);
				PdfPCell tipsCell = new PdfPCell();
				tipsCell.setBackgroundColor(COLOR_BG_LIGHT);
				tipsCell.setBorderColor(COLOR_BORDER);
				tipsCell.setBorderWidth(1f);
				tipsCell.setPadding(8f);
				Paragraph tipsHdr = new Paragraph("Caregiver Support & Home Guidance (Non-Diagnostic)", getFont(Font.BOLD, 9.5f, COLOR_PRIMARY));
				tipsHdr.setSpacingAfter(3f);
				tipsCell.addElement(tipsHdr);
				for (String tip : data.caregiverHomeTips()) {
					tipsCell.addElement(new Paragraph("• " + tip, getFont(Font.NORMAL, 8.5f, COLOR_MUTED)));
				}
				tipsTable.addCell(tipsCell);
				document.add(tipsTable);
			}

			// 3. Metadata Table (2-column key-value)
			PdfPTable metaTable = new PdfPTable(4);
			metaTable.setWidthPercentage(100f);
			metaTable.setWidths(new float[] { 22f, 28f, 22f, 28f });
			metaTable.setSpacingAfter(14f);

			addMetaRow(metaTable, "Report Reference:", data.reportReference(), "Case Reference:", data.caseReference());
			addMetaRow(metaTable, "Child Identifier:", data.childDisplayName() != null ? data.childDisplayName() : "Anonymous",
					"Screening Status:", isReviewed ? "Clinically Reviewed" : "Submitted for Review");
			addMetaRow(metaTable, "Submitted At:", data.submittedAt() != null ? DATE_FORMATTER.format(data.submittedAt()) : "—",
					"Generated At:", DATE_FORMATTER.format(data.generatedAt()));

			document.add(metaTable);

			// 3b. Clinician Review Section (if reviewed)
			if (isReviewed) {
				Paragraph reviewHeader = new Paragraph("Clinician Review & Clinical Governance Evaluation", getFont(Font.BOLD, 12, COLOR_PRIMARY));
				reviewHeader.setSpacingAfter(6f);
				document.add(reviewHeader);

				PdfPTable reviewTable = new PdfPTable(4);
				reviewTable.setWidthPercentage(100f);
				reviewTable.setWidths(new float[] { 22f, 28f, 22f, 28f });
				reviewTable.setSpacingAfter(6f);

				String docRef = data.clinicianReference() != null ? data.clinicianReference() : "Authorized Specialist";
				String appDate = data.reviewApprovedAt() != null ? DATE_FORMATTER.format(data.reviewApprovedAt()) : "—";
				String relDate = data.reviewReleasedAt() != null ? DATE_FORMATTER.format(data.reviewReleasedAt()) : "Pending release";

				addMetaRow(reviewTable, "Reviewing Clinician:", docRef, "Review Outcome:", "APPROVED");
				addMetaRow(reviewTable, "Approval Timestamp:", appDate, "Release Timestamp:", relDate);
				document.add(reviewTable);

				// Clinician Notes Box
				PdfPTable notesTable = new PdfPTable(1);
				notesTable.setWidthPercentage(100f);
				notesTable.setSpacingAfter(14f);

				PdfPCell noteCell = new PdfPCell();
				noteCell.setBackgroundColor(COLOR_BG_LIGHT);
				noteCell.setBorderColor(COLOR_BORDER);
				noteCell.setBorderWidth(1f);
				noteCell.setPadding(8f);

				Paragraph noteTitle = new Paragraph("Clinician Clinical Observations & Notes:", getFont(Font.BOLD, 9, COLOR_PRIMARY));
				noteTitle.setSpacingAfter(3f);
				noteCell.addElement(noteTitle);

				String notesBody = data.clinicianReviewNotes() != null && !data.clinicianReviewNotes().isBlank()
						? data.clinicianReviewNotes()
						: "No specific clinical notes documented.";
				Paragraph noteContent = new Paragraph(notesBody, getFont(Font.NORMAL, 9, Color.DARK_GRAY));
				noteCell.addElement(noteContent);

				notesTable.addCell(noteCell);
				document.add(notesTable);
			}

			// 4. Caregiver-Reported Intake Summary
			Paragraph intakeTitle = new Paragraph("Caregiver Intake & Presenting Profile", getFont(Font.BOLD, 12, COLOR_PRIMARY));
			intakeTitle.setSpacingAfter(6f);
			document.add(intakeTitle);

			PdfPTable intakeTable = new PdfPTable(4);
			intakeTable.setWidthPercentage(100f);
			intakeTable.setWidths(new float[] { 22f, 28f, 22f, 28f });
			intakeTable.setSpacingAfter(14f);

			String childAgeStr = data.ageMonths() != null ? (data.ageMonths() / 12) + " yrs " + (data.ageMonths() % 12) + " mo (" + data.ageMonths() + " months)" : "Not stated";
			String firstNoticeStr = data.firstConcernAgeMonths() != null ? data.firstConcernAgeMonths() + " months" : "Not stated";
			String concernsStr = data.presentingConcerns() != null && !data.presentingConcerns().isEmpty()
					? data.presentingConcerns().stream()
							.map(c -> c.replace("_", " ").toLowerCase())
							.map(c -> c.isEmpty() ? c : Character.toUpperCase(c.charAt(0)) + c.substring(1))
							.collect(java.util.stream.Collectors.joining(", "))
					: "General developmental screening";

			addMetaRow(intakeTable, "Child Age:", childAgeStr, "First Noticed:", firstNoticeStr);
			addMetaRow(intakeTable, "Location:", data.district() != null ? data.district() : "Not specified",
					"Primary Concerns:", concernsStr);

			document.add(intakeTable);

			// 5. Clean Numbered Questionnaire Responses Table (Doctor-friendly, no internal item codes)
			Paragraph questionsTitle = new Paragraph("Screening Questions & Caregiver Responses", getFont(Font.BOLD, 12, COLOR_PRIMARY));
			questionsTitle.setSpacingAfter(6f);
			document.add(questionsTitle);

			PdfPTable questionsTable = new PdfPTable(3);
			questionsTable.setWidthPercentage(100f);
			questionsTable.setWidths(new float[] { 8f, 72f, 20f });
			questionsTable.setHeaderRows(1);
			questionsTable.setSpacingAfter(14f);

			PdfPCell numHeader = createHeaderCell("#");
			numHeader.setHorizontalAlignment(Element.ALIGN_CENTER);
			questionsTable.addCell(numHeader);
			questionsTable.addCell(createHeaderCell("Screening Question"));
			questionsTable.addCell(createHeaderCell("Caregiver Answer"));

			if (data.items() != null && !data.items().isEmpty()) {
				for (int i = 0; i < data.items().size(); i++) {
					QuestionAnswerItem item = data.items().get(i);
					boolean alternate = (i % 2 == 1);

					// Simple sequential number (1, 2, 3...)
					PdfPCell numCell = createBodyCell(String.valueOf(i + 1), alternate);
					numCell.setHorizontalAlignment(Element.ALIGN_CENTER);
					numCell.setVerticalAlignment(Element.ALIGN_TOP);
					numCell.setPadding(7f);
					questionsTable.addCell(numCell);

					// Clean Question Text
					String prompt = item.questionText() != null && !item.questionText().isBlank()
							? item.questionText()
							: "Screening item " + (i + 1);
					PdfPCell textCell = createDynamicTextCell(prompt, alternate);
					textCell.setVerticalAlignment(Element.ALIGN_TOP);
					textCell.setPadding(7f);
					questionsTable.addCell(textCell);

					// Recorded Caregiver Answer
					String responseText = formatAnswer(item);
					PdfPCell respCell = createDynamicTextCell(responseText, alternate);
					respCell.setVerticalAlignment(Element.ALIGN_TOP);
					respCell.setPadding(7f);
					questionsTable.addCell(respCell);
				}
			} else {
				PdfPCell emptyCell = new PdfPCell(new Phrase("No screening responses recorded.", getFont(Font.ITALIC, 9, COLOR_MUTED)));
				emptyCell.setColspan(3);
				emptyCell.setPadding(10f);
				questionsTable.addCell(emptyCell);
			}

			document.add(questionsTable);

			// 7. Concluding Disclaimer & Regulatory Notice
			Paragraph footerNotice = new Paragraph(
					"NeuroDetect Preclinical Screening Architecture | This summary is cryptographically linked to immutable assessment record "
							+ data.assessmentId() + " (Checksum: " + data.submissionReference() + "). All rights reserved.",
					getFont(Font.ITALIC, 7.5f, COLOR_MUTED));
			footerNotice.setAlignment(Element.ALIGN_CENTER);
			footerNotice.setSpacingBefore(10f);
			document.add(footerNotice);

			document.close();
			return baos.toByteArray();
		} catch (Exception ex) {
			log.error("Failed to generate PDF report: ", ex);
			throw new IllegalStateException("Failed to render assessment summary PDF: " + ex.getMessage(), ex);
		}
	}

	private void addRatingRow(PdfPTable table, String label, Double rating, boolean alternate) {
		double val = rating != null ? Math.max(0.0, Math.min(10.0, rating)) : 0.0;
		int filled = (int) Math.round(val);
		StringBuilder bar = new StringBuilder("[");
		for (int i = 0; i < 10; i++) {
			bar.append(i < filled ? "#" : "-");
		}
		bar.append("]");
		table.addCell(createBodyCell(label, alternate));
		table.addCell(createBodyCell(String.format("%.1f / 10", val), alternate));
		table.addCell(createBodyCell(bar.toString(), alternate));
	}

	private String formatAnswer(QuestionAnswerItem item) {
		if ("SKIPPED".equalsIgnoreCase(item.answerStatus())) {
			return "[SKIPPED by caregiver]";
		}
		if ("UNRESOLVED".equalsIgnoreCase(item.answerStatus())) {
			return "[UNRESOLVED]";
		}
		if (item.normalizedAnswer() != null && !item.normalizedAnswer().isBlank()) {
			if (item.originalResponseText() != null && !item.originalResponseText().isBlank()
					&& !item.originalResponseText().equalsIgnoreCase(item.normalizedAnswer())) {
				return item.normalizedAnswer() + " (" + item.originalResponseText() + ")";
			}
			return item.normalizedAnswer();
		}
		if (item.originalResponseText() != null && !item.originalResponseText().isBlank()) {
			return item.originalResponseText();
		}
		return "—";
	}

	private void addMetaRow(PdfPTable table, String k1, String v1, String k2, String v2) {
		PdfPCell c1 = new PdfPCell(new Phrase(k1, getFont(Font.BOLD, 8.5f, COLOR_MUTED)));
		c1.setBorder(Rectangle.NO_BORDER);
		c1.setPadding(3f);
		table.addCell(c1);

		PdfPCell c2 = new PdfPCell(new Phrase(v1 != null ? v1 : "—", getFont(Font.NORMAL, 8.5f, COLOR_PRIMARY)));
		c2.setBorder(Rectangle.NO_BORDER);
		c2.setPadding(3f);
		table.addCell(c2);

		PdfPCell c3 = new PdfPCell(new Phrase(k2, getFont(Font.BOLD, 8.5f, COLOR_MUTED)));
		c3.setBorder(Rectangle.NO_BORDER);
		c3.setPadding(3f);
		table.addCell(c3);

		PdfPCell c4 = new PdfPCell(new Phrase(v2 != null ? v2 : "—", getFont(Font.NORMAL, 8.5f, COLOR_PRIMARY)));
		c4.setBorder(Rectangle.NO_BORDER);
		c4.setPadding(3f);
		table.addCell(c4);
	}

	private PdfPCell createHeaderCell(String text) {
		PdfPCell cell = new PdfPCell(new Phrase(text, getFont(Font.BOLD, 8.5f, Color.WHITE)));
		cell.setBackgroundColor(COLOR_PRIMARY);
		cell.setBorderColor(COLOR_BORDER);
		cell.setPadding(6f);
		return cell;
	}

	private PdfPCell createBodyCell(String text, boolean alternate) {
		PdfPCell cell = new PdfPCell(new Phrase(text, getFont(Font.NORMAL, 8f, COLOR_PRIMARY)));
		if (alternate) {
			cell.setBackgroundColor(COLOR_BG_LIGHT);
		}
		cell.setBorderColor(COLOR_BORDER);
		cell.setPadding(6f);
		return cell;
	}

	private PdfPCell createDynamicTextCell(String text, boolean alternate) {
		Font font = hasDevanagari(text) && devanagariBaseFont != null
				? new Font(devanagariBaseFont, 8f, Font.NORMAL, COLOR_PRIMARY)
				: getFont(Font.NORMAL, 8f, COLOR_PRIMARY);

		PdfPCell cell = new PdfPCell(new Phrase(text, font));
		if (alternate) {
			cell.setBackgroundColor(COLOR_BG_LIGHT);
		}
		cell.setBorderColor(COLOR_BORDER);
		cell.setPadding(6f);
		return cell;
	}

	private boolean hasDevanagari(String text) {
		if (text == null) return false;
		for (int i = 0; i < text.length(); i++) {
			Character.UnicodeBlock block = Character.UnicodeBlock.of(text.charAt(i));
			if (block == Character.UnicodeBlock.DEVANAGARI || block == Character.UnicodeBlock.DEVANAGARI_EXTENDED) {
				return true;
			}
		}
		return false;
	}

	private Font getFont(int style, float size, Color color) {
		if (standardBaseFont != null) {
			return new Font(standardBaseFont, size, style, color);
		}
		return new Font(Font.HELVETICA, size, style, color);
	}

	private static class HeaderFooterPageEvent extends PdfPageEventHelper {
		private final Font footerFont;
		private PdfTemplate totalPagesTemplate;

		public HeaderFooterPageEvent(Font footerFont) {
			this.footerFont = footerFont;
		}

		@Override
		public void onOpenDocument(PdfWriter writer, Document document) {
			totalPagesTemplate = writer.getDirectContent().createTemplate(30, 16);
		}

		@Override
		public void onEndPage(PdfWriter writer, Document document) {
			PdfContentByte cb = writer.getDirectContent();

			// Running Header
			if (writer.getPageNumber() > 1) {
				String headerText = "NeuroDetect Assessment Summary | Case Reference Confidential";
				ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
						new Phrase(headerText, footerFont),
						document.left(), document.top() + 18, 0);

				cb.setColorStroke(COLOR_BORDER);
				cb.setLineWidth(0.5f);
				cb.moveTo(document.left(), document.top() + 12);
				cb.lineTo(document.right(), document.top() + 12);
				cb.stroke();
			}

			// Running Footer
			String footerText = "Page " + writer.getPageNumber() + " of ";
			float textSize = footerFont.getBaseFont() != null ? footerFont.getBaseFont().getWidthPoint(footerText, footerFont.getSize()) : 40f;
			float textBase = document.bottom() - 20;

			cb.setColorStroke(COLOR_BORDER);
			cb.setLineWidth(0.5f);
			cb.moveTo(document.left(), document.bottom() - 8);
			cb.lineTo(document.right(), document.bottom() - 8);
			cb.stroke();

			ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
					new Phrase(footerText, footerFont),
					document.right() - 60, textBase, 0);

			cb.addTemplate(totalPagesTemplate, document.right() - 60 + textSize, textBase);

			String notice = "Confidential Preclinical Document — Not a Medical Diagnosis";
			ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
					new Phrase(notice, footerFont),
					document.left(), textBase, 0);
		}

		@Override
		public void onCloseDocument(PdfWriter writer, Document document) {
			ColumnText.showTextAligned(totalPagesTemplate, Element.ALIGN_LEFT,
					new Phrase(String.valueOf(writer.getPageNumber()), footerFont), 0, 0, 0);
		}
	}
}
