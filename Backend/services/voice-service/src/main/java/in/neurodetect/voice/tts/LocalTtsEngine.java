package in.neurodetect.voice.tts;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import in.neurodetect.voice.config.VoiceProperties;
import in.neurodetect.voice.exception.VoiceException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Local offline TTS engine controlled by Java voice-service.
 * Uses Piper ONNX when configured, or macOS native neural voices (Lekha for Hindi,
 * Rishi for Indian English & Hinglish) converted via afconvert to clean 22.05kHz mono 16-bit PCM WAV.
 */
@Component
public class LocalTtsEngine implements TtsEngine {

	private final VoiceProperties properties;

	public LocalTtsEngine(VoiceProperties properties) {
		this.properties = properties;
	}

	@Override
	public String voiceKeyFor(String language) {
		VoiceProperties.Tts tts = properties.getTts();
		if (hasPiperFor(language)) {
			return "piper-" + language;
		}
		return switch (language) {
			case "hi" -> "macos-" + tts.getHindiVoice() + "-" + tts.getSpeechRateWpm();
			case "hi-Latn" -> "macos-" + tts.getHinglishVoice() + "-" + tts.getSpeechRateWpm();
			default -> "macos-" + tts.getEnglishVoice() + "-" + tts.getSpeechRateWpm();
		};
	}

	@Override
	public RawSynthesis synthesizeWav(String renderedText, String language) {
		long startNs = System.nanoTime();
		if (hasPiperFor(language)) {
			return synthesizeWithPiper(renderedText, language, startNs);
		}
		return synthesizeWithMacOsSay(renderedText, language, startNs);
	}

	private boolean hasPiperFor(String language) {
		VoiceProperties.Tts tts = properties.getTts();
		if (tts.getPiperBinary() == null || tts.getPiperBinary().isBlank() || !Files.exists(Path.of(tts.getPiperBinary()))) {
			return false;
		}
		String model = "hi".equals(language) ? tts.getPiperHiModel() : tts.getPiperEnModel();
		return model != null && !model.isBlank() && Files.exists(Path.of(model));
	}

	private RawSynthesis synthesizeWithPiper(String renderedText, String language, long startNs) {
		VoiceProperties.Tts tts = properties.getTts();
		String modelPath = "hi".equals(language) ? tts.getPiperHiModel() : tts.getPiperEnModel();
		Path outWav = null;
		try {
			outWav = Files.createTempFile("nd-tts-piper-", ".wav");
			Process process = new ProcessBuilder(
					tts.getPiperBinary(),
					"--model", modelPath,
					"--output_file", outWav.toString())
					.redirectErrorStream(true)
					.start();
			try (OutputStream stdin = process.getOutputStream()) {
				stdin.write(renderedText.getBytes(StandardCharsets.UTF_8));
				stdin.flush();
			}
			boolean finished = process.waitFor(tts.getTimeoutSeconds(), TimeUnit.SECONDS);
			if (!finished || process.exitValue() != 0) {
				process.destroyForcibly();
				throw new VoiceException("TTS_SYNTHESIS_FAILED", "Local Piper TTS synthesis failed.", HttpStatus.BAD_GATEWAY);
			}
			byte[] wav = Files.readAllBytes(outWav);
			return new RawSynthesis(wav, "piper-onnx-" + language, elapsedSeconds(startNs));
		} catch (VoiceException ex) {
			throw ex;
		} catch (IOException | InterruptedException ex) {
			if (ex instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			throw new VoiceException("TTS_SYNTHESIS_FAILED", "Local Piper TTS synthesis failed.", HttpStatus.BAD_GATEWAY, ex);
		} finally {
			deleteQuietly(outWav);
		}
	}

	private RawSynthesis synthesizeWithMacOsSay(String renderedText, String language, long startNs) {
		VoiceProperties.Tts tts = properties.getTts();
		String voice = switch (language) {
			case "hi" -> tts.getHindiVoice();
			case "hi-Latn" -> tts.getHinglishVoice();
			default -> tts.getEnglishVoice();
		};
		Path aiffFile = null;
		Path wavFile = null;
		try {
			aiffFile = Files.createTempFile("nd-tts-say-", ".aiff");
			wavFile = Files.createTempFile("nd-tts-say-", ".wav");

			List<String> sayCmd = List.of(
					"/usr/bin/say",
					"-v", voice,
					"-r", String.valueOf(tts.getSpeechRateWpm()),
					"-o", aiffFile.toString(),
					renderedText);
			runAndCheck(sayCmd, tts.getTimeoutSeconds(), "say");

			List<String> convertCmd = List.of(
					"/usr/bin/afconvert",
					"-f", "WAVE",
					"-d", "LEI16@22050",
					"-c", "1",
					aiffFile.toString(),
					wavFile.toString());
			runAndCheck(convertCmd, tts.getTimeoutSeconds(), "afconvert");

			byte[] wav = Files.readAllBytes(wavFile);
			if (wav.length <= 44 || wav[0] != 'R' || wav[1] != 'I' || wav[2] != 'F' || wav[3] != 'F') {
				throw new VoiceException("TTS_SYNTHESIS_FAILED", "Generated WAV audio is invalid.", HttpStatus.BAD_GATEWAY);
			}
			return new RawSynthesis(wav, "java-voice-" + voice.toLowerCase() + "-" + language, elapsedSeconds(startNs));
		} catch (VoiceException ex) {
			throw ex;
		} catch (IOException ex) {
			throw new VoiceException("TTS_SYNTHESIS_FAILED", "Local speech synthesis I/O error.", HttpStatus.BAD_GATEWAY, ex);
		} finally {
			deleteQuietly(aiffFile);
			deleteQuietly(wavFile);
		}
	}

	private void runAndCheck(List<String> cmd, int timeoutSeconds, String label) {
		try {
			Process process = new ProcessBuilder(cmd)
					.redirectErrorStream(true)
					.start();
			boolean ok = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
			if (!ok) {
				process.destroyForcibly();
				throw new VoiceException("TTS_TIMEOUT", "Local speech synthesis timed out (" + label + ").", HttpStatus.GATEWAY_TIMEOUT);
			}
			if (process.exitValue() != 0) {
				throw new VoiceException("TTS_SYNTHESIS_FAILED", "Local speech synthesis failed (" + label + ").", HttpStatus.BAD_GATEWAY);
			}
		} catch (VoiceException ex) {
			throw ex;
		} catch (IOException | InterruptedException ex) {
			if (ex instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			throw new VoiceException("TTS_SERVICE_UNAVAILABLE", "Local speech engine unavailable (" + label + ").", HttpStatus.SERVICE_UNAVAILABLE, ex);
		}
	}

	private double elapsedSeconds(long startNs) {
		return Math.round(((System.nanoTime() - startNs) / 1_000_000_000.0) * 1000.0) / 1000.0;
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
