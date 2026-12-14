package in.neurodetect.aimodel.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Pure-Java JSONL dataset validator (ports ConvoAI-Neuro DatasetManifestValidator).
 * Validates SFT ({prompt, completion} or {messages}) and DPO ({prompt, chosen, rejected})
 * JSONL records, counts valid/invalid rows, scrubs PII, and calculates SHA-256.
 */
@Component
public class DatasetManifestValidator {

	private final ObjectMapper objectMapper;
	private final PiiScrubber piiScrubber;

	public DatasetManifestValidator(ObjectMapper objectMapper, PiiScrubber piiScrubber) {
		this.objectMapper = objectMapper;
		this.piiScrubber = piiScrubber;
	}

	public record ValidationReport(
			String detectedFormat,
			int totalLines,
			int validLines,
			int invalidLines,
			int piiRedactedLines,
			String sha256,
			String scrubbedJsonl,
			List<String> warnings) {
	}

	public ValidationReport validateAndScrubJsonl(String rawContent) {
		if (rawContent == null || rawContent.isBlank()) {
			return new ValidationReport("SFT_JSONL", 0, 0, 0, 0, sha256(""), "", List.of("EMPTY_FILE"));
		}

		String[] lines = rawContent.split("\\R");
		int total = 0;
		int valid = 0;
		int invalid = 0;
		int piiRedacted = 0;
		int dpoCount = 0;
		List<String> warnings = new ArrayList<>();
		StringBuilder scrubbedOut = new StringBuilder();

		for (int i = 0; i < lines.length; i++) {
			String line = lines[i].trim();
			if (line.isEmpty()) {
				continue;
			}
			total++;
			try {
				String working = line;
				if (piiScrubber.containsRawPii(working)) {
					working = piiScrubber.scrub(working);
					piiRedacted++;
				}
				JsonNode node = objectMapper.readTree(working);
				if (!node.isObject()) {
					invalid++;
					continue;
				}
				boolean isDpo = node.hasNonNull("prompt") && node.hasNonNull("chosen") && node.hasNonNull("rejected");
				boolean isSftPair = node.hasNonNull("prompt") && node.hasNonNull("completion");
				boolean isChatMessages = node.has("messages") && node.get("messages").isArray() && node.get("messages").size() >= 2;
				boolean isInstruction = node.hasNonNull("instruction") && node.hasNonNull("output");

				if (isDpo) {
					dpoCount++;
					valid++;
					scrubbedOut.append(working).append('\n');
				} else if (isSftPair || isChatMessages || isInstruction) {
					valid++;
					scrubbedOut.append(working).append('\n');
				} else {
					invalid++;
					if (warnings.size() < 5) {
						warnings.add("Line " + (i + 1) + ": missing prompt/completion, messages, or DPO chosen/rejected fields");
					}
				}
			} catch (Exception ex) {
				invalid++;
				if (warnings.size() < 5) {
					warnings.add("Line " + (i + 1) + ": malformed JSON");
				}
			}
		}

		String scrubbed = scrubbedOut.toString();
		String format = (valid > 0 && dpoCount * 2 >= valid) ? "DPO_JSONL" : "SFT_JSONL";
		if (piiRedacted > 0) {
			warnings.add("Automatically redacted PII in " + piiRedacted + " record(s)");
		}

		return new ValidationReport(format, total, valid, invalid, piiRedacted, sha256(scrubbed), scrubbed, warnings);
	}

	private String sha256(String content) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(md.digest(content.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 unavailable", ex);
		}
	}
}
