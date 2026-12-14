package in.neurodetect.voice.stt;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.junit.jupiter.api.Test;

class VoiceGuardrailsTests {

	private final PcmVadAnalyzer vad = new PcmVadAnalyzer();
	private final HallucinationGuard guard = new HallucinationGuard();
	private final CriticalDetailDetector detector = new CriticalDetailDetector();

	@Test
	void vadDetectsActiveSpeechAndRejectsPureSilence() {
		byte[] silentWav = buildPcmWav(16000, 1.0, 0);
		PcmVadAnalyzer.VadResult silent = vad.analyzeWav(silentWav, 320.0, 0.03);
		assertThat(silent.durationSeconds()).isBetween(0.95, 1.05);
		assertThat(silent.speechDetected()).isFalse();

		byte[] speechWav = buildPcmWav(16000, 1.0, 6000);
		PcmVadAnalyzer.VadResult active = vad.analyzeWav(speechWav, 320.0, 0.03);
		assertThat(active.durationSeconds()).isBetween(0.95, 1.05);
		assertThat(active.speechDetected()).isTrue();
		assertThat(active.clipped()).isFalse();
	}

	@Test
	void hallucinationGuardFiltersPhantomSubtitlesAndRepetitionLoops() {
		assertThat(guard.evaluate("Thank you for watching").rejectedAsHallucination()).isTrue();
		assertThat(guard.evaluate("[Music]").rejectedAsHallucination()).isTrue();
		assertThat(guard.evaluate("haan haan haan haan haan haan").rejectedAsHallucination()).isTrue();

		HallucinationGuard.GuardVerdict valid = guard.evaluate("Haan aksar school mein dhyaan bhatak jata hai");
		assertThat(valid.rejectedAsHallucination()).isFalse();
		assertThat(valid.cleanedText()).isEqualTo("Haan aksar school mein dhyaan bhatak jata hai");
	}

	@Test
	void criticalDetailDetectorFlagsSafetyUncertaintyAndMixedNegation() {
		var safety = detector.analyze("He had a seizure last year and stopped talking");
		assertThat(safety.hasSafetyKeyword()).isTrue();
		assertThat(safety.warnings()).contains("CRITICAL_SAFETY_OR_REGRESSION_DETAIL_DETECTED");

		var uncertain = detector.analyze("Mujhe pakka nahi pata shayad kabhi kabhi");
		assertThat(uncertain.hasUncertainty()).isTrue();
		assertThat(uncertain.warnings()).contains("CAREGIVER_UNCERTAINTY_EXPRESSED");

		var mixed = detector.analyze("Yes actually no not really");
		assertThat(mixed.hasNegation()).isTrue();
		assertThat(mixed.warnings()).contains("MIXED_AFFIRMATION_AND_NEGATION_VERIFY_CAREFULLY");
	}

	static byte[] buildPcmWav(int sampleRate, double seconds, int amplitude) {
		int numSamples = (int) (sampleRate * seconds);
		int dataSize = numSamples * 2;
		ByteBuffer buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
		buf.put("RIFF".getBytes());
		buf.putInt(36 + dataSize);
		buf.put("WAVE".getBytes());
		buf.put("fmt ".getBytes());
		buf.putInt(16);
		buf.putShort((short) 1);
		buf.putShort((short) 1);
		buf.putInt(sampleRate);
		buf.putInt(sampleRate * 2);
		buf.putShort((short) 2);
		buf.putShort((short) 16);
		buf.put("data".getBytes());
		buf.putInt(dataSize);
		for (int i = 0; i < numSamples; i++) {
			short sample = (short) Math.round(amplitude * Math.sin(2.0 * Math.PI * 440.0 * i / sampleRate));
			buf.putShort(sample);
		}
		return buf.array();
	}
}
