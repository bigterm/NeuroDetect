package in.neurodetect.voice.stt;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import in.neurodetect.voice.config.VoiceProperties;
import in.neurodetect.voice.exception.VoiceException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class SttService {

	private final VoiceProperties properties;
	private final AudioInputValidator validator;
	private final PcmVadAnalyzer vadAnalyzer;
	private final HallucinationGuard hallucinationGuard;
	private final CriticalDetailDetector detailDetector;
	private final SttEngine sttEngine;

	public SttService(
			VoiceProperties properties,
			AudioInputValidator validator,
			PcmVadAnalyzer vadAnalyzer,
			HallucinationGuard hallucinationGuard,
			CriticalDetailDetector detailDetector,
			SttEngine sttEngine) {
		this.properties = properties;
		this.validator = validator;
		this.vadAnalyzer = vadAnalyzer;
		this.hallucinationGuard = hallucinationGuard;
		this.detailDetector = detailDetector;
		this.sttEngine = sttEngine;
	}

	public SttDtos.SttResponse transcribe(MultipartFile audio, String clientRequestId, String languageHint) {
		long startNs = System.nanoTime();
		validator.validateAudio(audio);
		String requestedLang = validator.normalizeLanguageHint(languageHint);
		String requestId = (clientRequestId != null && !clientRequestId.isBlank())
				? clientRequestId.trim()
				: UUID.randomUUID().toString();

		Path rawFile = null;
		Path wavFile = null;
		try {
			byte[] rawBytes = audio.getBytes();
			rawFile = Files.createTempFile("nd-stt-in-", safeSuffix(audio.getOriginalFilename()));
			Files.write(rawFile, rawBytes);

			wavFile = normalizeTo16kMonoWav(rawFile, rawBytes);
			byte[] wavBytes = Files.readAllBytes(wavFile);

			PcmVadAnalyzer.VadResult vad = vadAnalyzer.analyzeWav(
					wavBytes,
					properties.getStt().getVadRmsThreshold(),
					properties.getStt().getMinSpeechRatio());

			if (vad.durationSeconds() > properties.getStt().getMaxDurationSeconds()) {
				throw new VoiceException("AUDIO_TOO_LONG",
						"Recording exceeds maximum allowed duration of " + (int) properties.getStt().getMaxDurationSeconds() + " seconds.",
						HttpStatus.BAD_REQUEST);
			}
			if (!vad.speechDetected()) {
				throw new VoiceException("NO_SPEECH_DETECTED",
						"No clear speech was detected in the recording. Please speak closer to the microphone and try again.",
						HttpStatus.UNPROCESSABLE_ENTITY);
			}

			SttDtos.RawTranscription raw = sttEngine.transcribeWav(wavFile, requestedLang);
			HallucinationGuard.GuardVerdict guard = hallucinationGuard.evaluate(raw.text());
			if (guard.rejectedAsHallucination()) {
				throw new VoiceException("TRANSCRIPT_UNRELIABLE",
						"Could not clearly recognize your answer. Please repeat clearly or choose an option.",
						HttpStatus.UNPROCESSABLE_ENTITY);
			}

			CriticalDetailDetector.DetailAnalysis detail = detailDetector.analyze(guard.cleanedText());
			List<String> warnings = new ArrayList<>();
			if (vad.clipped()) {
				warnings.add("AUDIO_CLIPPING_DETECTED");
			}
			warnings.addAll(guard.warnings());
			warnings.addAll(detail.warnings());

			double processingSec = Math.round(((System.nanoTime() - startNs) / 1_000_000_000.0) * 1000.0) / 1000.0;
			return new SttDtos.SttResponse(
					requestId,
					"TRANSCRIBED",
					guard.cleanedText(),
					raw.detectedLanguage(),
					requestedLang,
					raw.model(),
					vad.durationSeconds(),
					raw.inferenceSeconds(),
					processingSec,
					Boolean.TRUE,
					warnings);
		} catch (VoiceException ex) {
			throw ex;
		} catch (IOException ex) {
			throw new VoiceException("AUDIO_IO_ERROR", "Failed to read uploaded audio.", HttpStatus.BAD_REQUEST, ex);
		} finally {
			deleteQuietly(rawFile);
			if (wavFile != null && !wavFile.equals(rawFile)) {
				deleteQuietly(wavFile);
			}
		}
	}

	private Path normalizeTo16kMonoWav(Path inputFile, byte[] rawBytes) throws IOException {
		// Fast path: already 16kHz mono 16-bit PCM WAV
		if (rawBytes.length >= 44 && rawBytes[0] == 'R' && rawBytes[1] == 'I' && rawBytes[2] == 'F' && rawBytes[3] == 'F') {
			PcmVadAnalyzer.VadResult probe = vadAnalyzer.analyzeWav(rawBytes, 1.0, 0.0);
			if (probe.sampleRate() == 16000 && probe.channels() == 1 && probe.durationSeconds() > 0) {
				return inputFile;
			}
		}

		Path outWav = Files.createTempFile("nd-stt-16k-", ".wav");
		try {
			Process process = new ProcessBuilder(
					properties.getFfmpegBinary(),
					"-y",
					"-i", inputFile.toString(),
					"-ar", "16000",
					"-ac", "1",
					"-c:a", "pcm_s16le",
					outWav.toString())
					.redirectErrorStream(true)
					.start();
			boolean ok = process.waitFor(20, TimeUnit.SECONDS);
			if (!ok || process.exitValue() != 0) {
				process.destroyForcibly();
				deleteQuietly(outWav);
				throw new VoiceException("AUDIO_DECODE_FAILED", "Uploaded audio could not be decoded to WAV.", HttpStatus.BAD_REQUEST);
			}
			return outWav;
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			deleteQuietly(outWav);
			throw new VoiceException("AUDIO_DECODE_FAILED", "Audio decoding interrupted.", HttpStatus.INTERNAL_SERVER_ERROR, ex);
		}
	}

	private String safeSuffix(String filename) {
		if (filename == null || !filename.contains(".")) {
			return ".webm";
		}
		String ext = filename.substring(filename.lastIndexOf('.')).replaceAll("[^.A-Za-z0-9]", "");
		return ext.isBlank() ? ".webm" : ext;
	}

	private void deleteQuietly(Path path) {
		if (path != null) {
			try {
				Files.deleteIfExists(path);
			} catch (IOException ignored) {
			}
		}
	}
}
