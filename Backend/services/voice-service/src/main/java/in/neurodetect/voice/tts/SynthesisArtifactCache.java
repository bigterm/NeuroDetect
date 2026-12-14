package in.neurodetect.voice.tts;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import in.neurodetect.voice.config.VoiceProperties;
import org.springframework.stereotype.Component;

/**
 * Two-tier SHA-256 WAV cache (bounded LRU in-memory + disk-persisted artifacts)
 * so all 733 trilingual questions play with near-zero latency after first synthesis.
 */
@Component
public class SynthesisArtifactCache {

	public record CachedWav(byte[] wavBytes, String model, double durationSeconds) {
	}

	private final Map<String, CachedWav> memoryCache;
	private final Path diskDir;
	private final AtomicLong hits = new AtomicLong();
	private final AtomicLong misses = new AtomicLong();

	public SynthesisArtifactCache(VoiceProperties properties) {
		int maxEntries = Math.max(64, properties.getTts().getMaxMemoryEntries());
		this.memoryCache = Collections.synchronizedMap(new LinkedHashMap<>(128, 0.75f, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, CachedWav> eldest) {
				return size() > maxEntries;
			}
		});
		this.diskDir = Path.of(properties.getTts().getCacheDir());
		try {
			Files.createDirectories(this.diskDir);
		} catch (IOException ignored) {
		}
	}

	public String cacheKey(String language, String voiceKey, String renderedText) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			String raw = language + "|" + voiceKey + "|" + renderedText;
			return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 unavailable", ex);
		}
	}

	public Optional<CachedWav> get(String key, String fallbackModel, double fallbackDuration) {
		CachedWav inMem = memoryCache.get(key);
		if (inMem != null) {
			hits.incrementAndGet();
			return Optional.of(inMem);
		}
		Path file = diskDir.resolve(key + ".wav");
		if (Files.isRegularFile(file)) {
			try {
				byte[] bytes = Files.readAllBytes(file);
				if (bytes.length > 44 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F') {
					CachedWav loaded = new CachedWav(bytes, fallbackModel, fallbackDuration);
					memoryCache.put(key, loaded);
					hits.incrementAndGet();
					return Optional.of(loaded);
				}
			} catch (IOException ignored) {
			}
		}
		misses.incrementAndGet();
		return Optional.empty();
	}

	public void put(String key, CachedWav wav) {
		memoryCache.put(key, wav);
		Path file = diskDir.resolve(key + ".wav");
		try {
			Files.createDirectories(diskDir);
			Files.write(file, wav.wavBytes());
		} catch (IOException ignored) {
		}
	}

	public TtsDtos.CacheStats stats() {
		return new TtsDtos.CacheStats(memoryCache.size(), hits.get(), misses.get(), diskDir.toString());
	}
}
