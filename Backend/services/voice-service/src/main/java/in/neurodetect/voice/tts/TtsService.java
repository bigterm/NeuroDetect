package in.neurodetect.voice.tts;

import java.util.Optional;

import in.neurodetect.voice.config.VoiceProperties;
import in.neurodetect.voice.exception.VoiceException;
import in.neurodetect.voice.stt.PcmVadAnalyzer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TtsService {

	private final VoiceProperties properties;
	private final PronunciationRenderer pronunciationRenderer;
	private final SynthesisArtifactCache cache;
	private final TtsEngine ttsEngine;
	private final PcmVadAnalyzer vadAnalyzer;

	public TtsService(
			VoiceProperties properties,
			PronunciationRenderer pronunciationRenderer,
			SynthesisArtifactCache cache,
			TtsEngine ttsEngine,
			PcmVadAnalyzer vadAnalyzer) {
		this.properties = properties;
		this.pronunciationRenderer = pronunciationRenderer;
		this.cache = cache;
		this.ttsEngine = ttsEngine;
		this.vadAnalyzer = vadAnalyzer;
	}

	public TtsDtos.SynthesizedAudio synthesize(TtsDtos.TtsRequest request) {
		if (request == null || request.text() == null || request.text().isBlank()) {
			throw new VoiceException("EMPTY_TEXT", "Text to synthesize must not be blank.", HttpStatus.BAD_REQUEST);
		}
		if (request.text().length() > properties.getTts().getMaxTextLength()) {
			throw new VoiceException("TEXT_TOO_LONG",
					"Text exceeds maximum length of " + properties.getTts().getMaxTextLength() + " characters.",
					HttpStatus.BAD_REQUEST);
		}

		String lang = pronunciationRenderer.normalizeLanguage(request.language());
		String rendered = pronunciationRenderer.render(request.text(), lang);
		String voiceKey = ttsEngine.voiceKeyFor(lang);
		String key = cache.cacheKey(lang, voiceKey, rendered);

		Optional<SynthesisArtifactCache.CachedWav> cached = cache.get(key, voiceKey, 1.0);
		if (cached.isPresent()) {
			SynthesisArtifactCache.CachedWav wav = cached.get();
			double duration = wav.durationSeconds();
			if (duration <= 0) {
				duration = Math.max(0.25, vadAnalyzer.analyzeWav(wav.wavBytes(), 1.0, 0.0).durationSeconds());
			}
			return new TtsDtos.SynthesizedAudio(wav.wavBytes(), wav.model(), lang, duration, 0.0, true);
		}

		TtsEngine.RawSynthesis synthesized = ttsEngine.synthesizeWav(rendered, lang);
		double duration = Math.max(0.25, vadAnalyzer.analyzeWav(synthesized.wavBytes(), 1.0, 0.0).durationSeconds());
		cache.put(key, new SynthesisArtifactCache.CachedWav(synthesized.wavBytes(), synthesized.model(), duration));

		return new TtsDtos.SynthesizedAudio(
				synthesized.wavBytes(),
				synthesized.model(),
				lang,
				duration,
				synthesized.inferenceSeconds(),
				false);
	}

	public TtsDtos.CacheStats cacheStats() {
		return cache.stats();
	}
}
