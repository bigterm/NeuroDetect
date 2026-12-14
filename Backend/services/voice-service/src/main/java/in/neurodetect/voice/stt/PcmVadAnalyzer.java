package in.neurodetect.voice.stt;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.springframework.stereotype.Component;

/**
 * Pure-Java 16-bit PCM WAV Voice Activity Detector (ports ConvoAI-Neuro vad.py).
 * Parses RIFF WAV chunks, calculates duration, 20ms frame RMS energy, active speech ratio,
 * and flags silent or clipped recordings before invoking STT inference.
 */
@Component
public class PcmVadAnalyzer {

	public record VadResult(
			double durationSeconds,
			int sampleRate,
			int channels,
			double activeSpeechRatio,
			double averageRms,
			double peakAmplitude,
			boolean speechDetected,
			boolean clipped) {
	}

	public VadResult analyzeWav(byte[] wavBytes, double rmsThreshold, double minSpeechRatio) {
		if (wavBytes == null || wavBytes.length < 44
				|| wavBytes[0] != 'R' || wavBytes[1] != 'I' || wavBytes[2] != 'F' || wavBytes[3] != 'F') {
			return new VadResult(0.0, 0, 0, 0.0, 0.0, 0.0, false, false);
		}

		ByteBuffer buf = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN);
		int channels = 1;
		int sampleRate = 16000;
		int bitsPerSample = 16;
		int dataOffset = -1;
		int dataLength = 0;

		int pos = 12;
		while (pos + 8 <= wavBytes.length) {
			String chunkId = new String(wavBytes, pos, 4);
			int chunkSize = buf.getInt(pos + 4);
			int chunkDataStart = pos + 8;
			if ("fmt ".equals(chunkId) && chunkDataStart + 16 <= wavBytes.length) {
				channels = Short.toUnsignedInt(buf.getShort(chunkDataStart + 2));
				sampleRate = buf.getInt(chunkDataStart + 4);
				bitsPerSample = Short.toUnsignedInt(buf.getShort(chunkDataStart + 14));
			} else if ("data".equals(chunkId)) {
				dataOffset = chunkDataStart;
				dataLength = Math.min(Math.max(0, chunkSize), wavBytes.length - chunkDataStart);
				break;
			}
			int advance = 8 + Math.max(0, chunkSize) + (chunkSize % 2);
			if (advance <= 0) {
				break;
			}
			pos += advance;
		}

		if (dataOffset < 0 || dataLength <= 0 || sampleRate <= 0 || channels <= 0 || bitsPerSample != 16) {
			return new VadResult(0.0, sampleRate, channels, 0.0, 0.0, 0.0, false, false);
		}

		int bytesPerSample = 2 * channels;
		int totalFrames = dataLength / bytesPerSample;
		double durationSeconds = (double) totalFrames / sampleRate;

		int windowFrames = Math.max(1, (int) (sampleRate * 0.02)); // 20ms frames
		int totalWindows = 0;
		int activeWindows = 0;
		double sumRms = 0.0;
		double peak = 0.0;
		int clippedSamples = 0;

		int frameIndex = 0;
		while (frameIndex < totalFrames) {
			int end = Math.min(totalFrames, frameIndex + windowFrames);
			double sumSquares = 0.0;
			int count = 0;
			for (int f = frameIndex; f < end; f++) {
				int bytePos = dataOffset + f * bytesPerSample;
				short sample = buf.getShort(bytePos);
				double abs = Math.abs((double) sample);
				if (abs > peak) {
					peak = abs;
				}
				if (abs >= 32760.0) {
					clippedSamples++;
				}
				sumSquares += sample * (double) sample;
				count++;
			}
			double rms = count > 0 ? Math.sqrt(sumSquares / count) : 0.0;
			sumRms += rms;
			totalWindows++;
			if (rms >= rmsThreshold) {
				activeWindows++;
			}
			frameIndex = end;
		}

		double activeRatio = totalWindows == 0 ? 0.0 : (double) activeWindows / totalWindows;
		double avgRms = totalWindows == 0 ? 0.0 : sumRms / totalWindows;
		boolean speechDetected = activeRatio >= minSpeechRatio && avgRms >= (rmsThreshold * 0.25);
		boolean clipped = totalFrames > 0 && ((double) clippedSamples / totalFrames) > 0.05;

		return new VadResult(
				round3(durationSeconds),
				sampleRate,
				channels,
				round3(activeRatio),
				round2(avgRms),
				round2(peak),
				speechDetected,
				clipped);
	}

	private double round2(double v) {
		return Math.round(v * 100.0) / 100.0;
	}

	private double round3(double v) {
		return Math.round(v * 1000.0) / 1000.0;
	}
}
