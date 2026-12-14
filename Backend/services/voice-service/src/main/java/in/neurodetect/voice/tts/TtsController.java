package in.neurodetect.voice.tts;

import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TtsController {

	private final TtsService ttsService;

	public TtsController(TtsService ttsService) {
		this.ttsService = ttsService;
	}

	@PostMapping(path = "/synthesize", consumes = MediaType.APPLICATION_JSON_VALUE, produces = "audio/wav")
	public ResponseEntity<byte[]> synthesize(@Valid @RequestBody TtsDtos.TtsRequest request) {
		TtsDtos.SynthesizedAudio audio = ttsService.synthesize(request);
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType("audio/wav"))
				.header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
				.header("X-TTS-Model", audio.model())
				.header("X-TTS-Language", audio.language())
				.header("X-TTS-Duration-Seconds", Double.toString(audio.durationSeconds()))
				.header("X-TTS-Inference-Seconds", Double.toString(audio.inferenceSeconds()))
				.header("X-TTS-Cache", audio.cacheHit() ? "HIT" : "MISS")
				.body(audio.wavBytes());
	}

	@GetMapping("/api/v1/voice/cache/stats")
	public TtsDtos.CacheStats cacheStats() {
		return ttsService.cacheStats();
	}
}
