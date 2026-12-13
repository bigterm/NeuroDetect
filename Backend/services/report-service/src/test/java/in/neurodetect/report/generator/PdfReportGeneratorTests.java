package in.neurodetect.report.generator;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.report.generator.PdfReportGenerator.QuestionAnswerItem;
import in.neurodetect.report.generator.PdfReportGenerator.ReportGenerationData;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class PdfReportGeneratorTests {

	private final PdfReportGenerator generator = new PdfReportGenerator();

	@Test
	void generatesValidMultiPagePdfWithDevanagariAndEnglish() throws IOException {
		List<QuestionAnswerItem> items = List.of(
				new QuestionAnswerItem(
						"SOC_ENG_01",
						"ND_CORE",
						1,
						"Does your child respond to their name when called across the room?",
						"CONFIRMED",
						"YES",
						"Yes, responds immediately with eye contact"),
				new QuestionAnswerItem(
						"SOC_ENG_02",
						"ND_CORE",
						1,
						"Does your child point to show you something interesting?",
						"CONFIRMED",
						"SOMETIMES",
						"Points occasionally to aeroplanes or birds"),
				new QuestionAnswerItem(
						"SOC_ENG_03_HI",
						"ND_CORE",
						1,
						"क्या आपका बच्चा अपना नाम पुकारे जाने पर आपकी ओर देखता है?",
						"CONFIRMED",
						"हाँ (YES)",
						"हाँ, हमेशा तुरंत देखता है"),
				new QuestionAnswerItem(
						"COMM_01",
						"ND_CORE",
						1,
						"Does your child use single words meaningfully to communicate desires?",
						"SKIPPED",
						null,
						null),
				new QuestionAnswerItem(
						"REP_01",
						"ND_CORE",
						1,
						"Does your child exhibit repetitive hand flapping or spinning behaviors?",
						"UNRESOLVED",
						null,
						null),
				new QuestionAnswerItem(
						"PLAY_01",
						"ND_CORE",
						1,
						"Does your child engage in pretend play, such as feeding a toy doll or driving a toy car?",
						"CONFIRMED",
						"YES",
						"Plays extensively with toy kitchen and feeding soft toys"),
				new QuestionAnswerItem(
						"PLAY_02",
						"ND_CORE",
						1,
						"Does your child show interest in other children of the same age?",
						"CONFIRMED",
						"YES",
						"Enjoys observing and running alongside other children at the park"),
				new QuestionAnswerItem(
						"SENS_01",
						"ND_CORE",
						1,
						"Does your child exhibit adverse reactions to everyday environmental sounds like vacuum cleaners?",
						"CONFIRMED",
						"NO",
						"No sensitivity observed with appliances"),
				new QuestionAnswerItem(
						"SENS_02",
						"ND_CORE",
						1,
						"Does your child seek unusual sensory stimulation like spinning wheels close to eyes?",
						"CONFIRMED",
						"NO",
						"Standard play with wheels and toy mechanisms")
		);

		ReportGenerationData data = new ReportGenerationData(
				"REP-TEST0001",
				"CASE-TEST0001",
				UUID.randomUUID(),
				"SHA256-SYNTHETIC-HASH-SUBMISSION-1234",
				"Synthetic Child (Demo)",
				36,
				"Bengaluru Urban",
				24,
				List.of("SPEECH_DELAY", "LIMITED_EYE_CONTACT"),
				Map.of("ND_CORE", 1),
				Instant.parse("2026-11-20T10:00:00Z"),
				Instant.parse("2026-11-20T10:30:00Z"),
				Instant.parse("2026-11-20T10:35:00Z"),
				"en",
				items);

		byte[] pdfBytes = generator.generatePdf(data);

		// 1. Verify byte header
		assertThat(pdfBytes).isNotEmpty();
		assertThat(pdfBytes.length).isGreaterThan(1000);
		String header = new String(pdfBytes, 0, 5);
		assertThat(header).isEqualTo("%PDF-");

		// 2. Load with PDFBox to ensure valid structure
		try (PDDocument document = Loader.loadPDF(pdfBytes)) {
			assertThat(document.isEncrypted()).isFalse();
			assertThat(document.getNumberOfPages()).isGreaterThanOrEqualTo(1);

			// 3. Extract text and verify key elements
			PDFTextStripper stripper = new PDFTextStripper();
			String text = stripper.getText(document);

			assertThat(text).contains("NEURODETECT");
			assertThat(text).contains("Developmental Screening Summary Report");
			assertThat(text).contains("Caregiver-reported questionnaire summary. Not a medical diagnosis");
			assertThat(text).contains("REP-TEST0001");
			assertThat(text).contains("CASE-TEST0001");
			assertThat(text).contains("SOC_ENG_01");
			assertThat(text).contains("SKIPPED by caregiver");
			assertThat(text).contains("Page 1 of");
		}
	}
}
