package in.neurodetect.voice.tts;

public interface TtsEngine {

	record RawSynthesis(byte[] wavBytes, String model, double inferenceSeconds) {
	}

	String voiceKeyFor(String language);

	RawSynthesis synthesizeWav(String renderedText, String language);
}
