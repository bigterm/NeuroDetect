package in.neurodetect.voice.stt;

import java.util.Locale;
import java.util.Set;

import in.neurodetect.voice.config.VoiceProperties;
import in.neurodetect.voice.exception.VoiceException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class AudioInputValidator {

	private static final Set<String> ALLOWED_LANGUAGES = Set.of("auto", "en", "hi", "hi-Latn");
	private static final Set<String> ALLOWED_EXTENSIONS = Set.of("wav", "webm", "ogg", "mp4", "m4a", "mp3", "flac");

	private final VoiceProperties properties;

	public AudioInputValidator(VoiceProperties properties) {
		this.properties = properties;
	}

	public void validateAudio(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new VoiceException("EMPTY_AUDIO", "No audio data was uploaded.", HttpStatus.BAD_REQUEST);
		}
		if (file.getSize() > properties.getStt().getMaxUploadBytes()) {
			throw new VoiceException("AUDIO_TOO_LARGE", "Uploaded audio exceeds the maximum allowed size.", HttpStatus.PAYLOAD_TOO_LARGE);
		}
		String filename = file.getOriginalFilename();
		if (filename != null && filename.contains(".")) {
			String ext = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
			if (!ALLOWED_EXTENSIONS.contains(ext)) {
				throw new VoiceException("UNSUPPORTED_AUDIO_FORMAT", "Unsupported audio format: " + ext, HttpStatus.UNSUPPORTED_MEDIA_TYPE);
			}
		}
	}

	public String normalizeLanguageHint(String hint) {
		if (hint == null || hint.isBlank()) {
			return "auto";
		}
		String trimmed = hint.trim();
		if ("hi-latn".equalsIgnoreCase(trimmed) || "hinglish".equalsIgnoreCase(trimmed)) {
			return "hi-Latn";
		}
		String lower = trimmed.toLowerCase(Locale.ROOT);
		if (ALLOWED_LANGUAGES.contains(lower)) {
			return lower;
		}
		throw new VoiceException("UNSUPPORTED_LANGUAGE", "Supported language hints are auto, en, hi, and hi-Latn.", HttpStatus.BAD_REQUEST);
	}
}
