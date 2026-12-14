package in.neurodetect.voice.tts;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import in.neurodetect.voice.config.VoiceProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VoiceTtsUnitTests {

	private final PronunciationRenderer renderer = new PronunciationRenderer();

	@Test
	void rendersEnglishHindiAndHinglishClearly() {
		assertThat(renderer.render("Does ASD/ADHD show before age 3–4", "en"))
				.isEqualTo("Does Autism Spectrum or A D H D show before age 3 to 4.");
		assertThat(renderer.render("क्या बच्चे में ASD के लक्षण हैं", "hi"))
				.isEqualTo("क्या बच्चे में ऑटिज़्म के लक्षण हैं।");
		assertThat(renderer.render("Kya 3–4 saal mein ASD/ADHD dikha", "hi-Latn"))
				.isEqualTo("Kya 3 se 4 saal mein Autism ya A D H D dikha.");
	}

	@Test
	void cachePersistsToDiskAndServesHits(@TempDir Path tempDir) {
		VoiceProperties props = new VoiceProperties();
		props.getTts().setCacheDir(tempDir.toString());
		SynthesisArtifactCache cache = new SynthesisArtifactCache(props);

		String key = cache.cacheKey("en", "macos-Rishi-165", "Hello.");
		assertThat(cache.get(key, "macos-Rishi-165", 1.0)).isEmpty();

		byte[] fakeWav = new byte[64];
		fakeWav[0] = 'R';
		fakeWav[1] = 'I';
		fakeWav[2] = 'F';
		fakeWav[3] = 'F';
		cache.put(key, new SynthesisArtifactCache.CachedWav(fakeWav, "java-voice-rishi-en", 1.2));

		var hit = cache.get(key, "java-voice-rishi-en", 1.2);
		assertThat(hit).isPresent();
		assertThat(hit.get().wavBytes()).hasSize(64);
		assertThat(cache.stats().hits()).isEqualTo(1);
		assertThat(cache.stats().misses()).isEqualTo(1);

		// Fresh instance reads back from disk cache
		SynthesisArtifactCache restartedCache = new SynthesisArtifactCache(props);
		assertThat(restartedCache.get(key, "java-voice-rishi-en", 1.2)).isPresent();
	}
}
