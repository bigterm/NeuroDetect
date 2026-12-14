package in.neurodetect.conversation.conversation;

import java.util.Locale;

public enum InteractionMode {
	TEXT_ONLY,
	TEXT_AND_AUDIO,
	AUDIO_ONLY;

	public static InteractionMode fromStringOrDefault(String value) {
		if (value == null || value.isBlank()) {
			return TEXT_AND_AUDIO;
		}
		String normalized = value.trim().toUpperCase(Locale.ROOT).replace('-', '_');
		return switch (normalized) {
			case "TEXT_ONLY", "TEXT" -> TEXT_ONLY;
			case "AUDIO_ONLY", "AUDIO", "VOICE_ONLY", "VOICE" -> AUDIO_ONLY;
			case "TEXT_AND_AUDIO", "TEXT_AUDIO", "BOTH" -> TEXT_AND_AUDIO;
			default -> null;
		};
	}
}
