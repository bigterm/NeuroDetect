package in.neurodetect.voice.stt;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import in.neurodetect.voice.config.VoiceProperties;
import in.neurodetect.voice.exception.VoiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Local offline STT engine invoked by Java voice-service.
 * Prefers native whisper.cpp (whisper-cli) when installed and configured; falls back cleanly
 * to a one-shot local faster-whisper worker process (no persistent Python web server required).
 */
@Component
public class LocalWhisperSttEngine implements SttEngine {

	private static final Logger LOGGER = LoggerFactory.getLogger(LocalWhisperSttEngine.class);

	private final VoiceProperties properties;
	private final ObjectMapper objectMapper;

	public LocalWhisperSttEngine(VoiceProperties properties, ObjectMapper objectMapper) {
		this.properties = properties;
		this.objectMapper = objectMapper;
	}

	@Override
	public SttDtos.RawTranscription transcribeWav(Path wav16kMonoPath, String languageHint) {
		long startNs = System.nanoTime();
		VoiceProperties.Stt stt = properties.getStt();

		// 1. Native whisper-cli (whisper.cpp) if configured and present
		if (stt.getWhisperModelPath() != null && !stt.getWhisperModelPath().isBlank()
				&& Files.exists(Path.of(stt.getWhisperModelPath()))) {
			return runWhisperCli(wav16kMonoPath, languageHint, startNs);
		}

		// 2. Local one-shot faster-whisper worker (using existing offline .venv)
		if (stt.getPythonWhisperBin() != null && !stt.getPythonWhisperBin().isBlank()
				&& Files.exists(Path.of(stt.getPythonWhisperBin()))) {
			return runOneShotLocalWhisper(wav16kMonoPath, languageHint, startNs);
		}

		throw new VoiceException(
				"STT_ENGINE_NOT_CONFIGURED",
				"No local offline Whisper engine is configured. Set VOICE_WHISPER_MODEL_PATH (whisper-cli) or VOICE_PYTHON_WHISPER_BIN.",
				HttpStatus.SERVICE_UNAVAILABLE);
	}

	private SttDtos.RawTranscription runWhisperCli(Path wavPath, String languageHint, long startNs) {
		VoiceProperties.Stt stt = properties.getStt();
		List<String> cmd = new ArrayList<>();
		cmd.add(stt.getWhisperCliBinary());
		cmd.add("-m");
		cmd.add(stt.getWhisperModelPath());
		cmd.add("-f");
		cmd.add(wavPath.toString());
		cmd.add("--no-timestamps");
		cmd.add("--no-prints");
		if ("en".equals(languageHint) || "hi".equals(languageHint)) {
			cmd.add("-l");
			cmd.add(languageHint);
		} else if ("hi-Latn".equals(languageHint)) {
			cmd.add("-l");
			cmd.add("auto");
			cmd.add("--prompt");
			cmd.add("Haan, nahi, kabhi-kabhi, aksar, pata nahi, mera bachcha dhyaan nahi deta, eye contact aur baat karne mein dikkat hoti hai.");
		} else {
			cmd.add("-l");
			cmd.add("auto");
		}
		String output = runProcess(cmd, stt.getTimeoutSeconds(), "whisper-cli");
		double inferenceSec = elapsedSeconds(startNs);
		String lang = "auto".equals(languageHint) ? "en" : languageHint;
		return new SttDtos.RawTranscription(output.trim(), lang, "whisper-cpp-local", inferenceSec);
	}

	private SttDtos.RawTranscription runOneShotLocalWhisper(Path wavPath, String languageHint, long startNs) {
		VoiceProperties.Stt stt = properties.getStt();
		String whisperLang = switch (languageHint) {
			case "en" -> "en";
			case "hi" -> "hi";
			default -> "";
		};
		String script = """
				import json, sys
				from faster_whisper import WhisperModel
				wav_path, model_name, lang = sys.argv[1], sys.argv[2], sys.argv[3]
				model = WhisperModel(model_name, device="cpu", compute_type="int8")
				kwargs = {"beam_size": 3, "vad_filter": False}
				if lang:
				    kwargs["language"] = lang
				segments, info = model.transcribe(wav_path, **kwargs)
				text = " ".join(seg.text.strip() for seg in segments).strip()
				print(json.dumps({"text": text, "language": getattr(info, "language", lang or "en")}))
				""";
		List<String> cmd = List.of(
				stt.getPythonWhisperBin(),
				"-c",
				script,
				wavPath.toString(),
				stt.getWhisperModelName(),
				whisperLang);
		String output = runProcess(cmd, stt.getTimeoutSeconds(), "local-whisper-worker");
		double inferenceSec = elapsedSeconds(startNs);
		try {
			// Take last JSON line in case model emits startup warnings
			String[] lines = output.strip().split("\\R");
			String jsonLine = lines[lines.length - 1];
			JsonNode node = objectMapper.readTree(jsonLine);
			String text = node.path("text").asText("").trim();
			String detected = node.path("language").asText("en");
			if ("hi-Latn".equals(languageHint)) {
				detected = "hi-Latn";
			}
			return new SttDtos.RawTranscription(text, detected, "faster-whisper-" + stt.getWhisperModelName(), inferenceSec);
		} catch (Exception ex) {
			LOGGER.warn("Failed to parse local whisper JSON output: {}", ex.getMessage());
			throw new VoiceException("TRANSCRIPTION_FAILED", "Local speech recognition output could not be parsed.", HttpStatus.BAD_GATEWAY, ex);
		}
	}

	private String runProcess(List<String> cmd, int timeoutSeconds, String label) {
		try {
			Process process = new ProcessBuilder(cmd)
					.redirectErrorStream(false)
					.start();
			boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
			if (!finished) {
				process.destroyForcibly();
				throw new VoiceException("STT_TIMEOUT", "Local speech recognition timed out.", HttpStatus.GATEWAY_TIMEOUT);
			}
			String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			if (process.exitValue() != 0) {
				String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
				LOGGER.warn("{} exited with code {}: {}", label, process.exitValue(), stderr);
				throw new VoiceException("TRANSCRIPTION_FAILED", "Local speech recognition failed.", HttpStatus.BAD_GATEWAY);
			}
			return stdout;
		} catch (VoiceException ex) {
			throw ex;
		} catch (IOException | InterruptedException ex) {
			if (ex instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			throw new VoiceException("STT_SERVICE_UNAVAILABLE", "Local speech recognition process could not be started.", HttpStatus.SERVICE_UNAVAILABLE, ex);
		}
	}

	private double elapsedSeconds(long startNs) {
		return Math.round(((System.nanoTime() - startNs) / 1_000_000_000.0) * 1000.0) / 1000.0;
	}
}
