package in.neurodetect.voice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "voice")
public class VoiceProperties {

	private String ffmpegBinary = "/opt/homebrew/bin/ffmpeg";
	private Stt stt = new Stt();
	private Tts tts = new Tts();

	public String getFfmpegBinary() {
		return ffmpegBinary;
	}

	public void setFfmpegBinary(String ffmpegBinary) {
		this.ffmpegBinary = ffmpegBinary;
	}

	public Stt getStt() {
		return stt;
	}

	public void setStt(Stt stt) {
		this.stt = stt;
	}

	public Tts getTts() {
		return tts;
	}

	public void setTts(Tts tts) {
		this.tts = tts;
	}

	public static class Stt {
		private long maxUploadBytes = 10_485_760L;
		private double maxDurationSeconds = 90.0;
		private double minSpeechRatio = 0.03;
		private double vadRmsThreshold = 320.0;
		private String whisperCliBinary = "whisper-cli";
		private String whisperModelPath = "";
		private String pythonWhisperBin = "";
		private String whisperModelName = "small";
		private int timeoutSeconds = 60;

		public long getMaxUploadBytes() { return maxUploadBytes; }
		public void setMaxUploadBytes(long maxUploadBytes) { this.maxUploadBytes = maxUploadBytes; }
		public double getMaxDurationSeconds() { return maxDurationSeconds; }
		public void setMaxDurationSeconds(double maxDurationSeconds) { this.maxDurationSeconds = maxDurationSeconds; }
		public double getMinSpeechRatio() { return minSpeechRatio; }
		public void setMinSpeechRatio(double minSpeechRatio) { this.minSpeechRatio = minSpeechRatio; }
		public double getVadRmsThreshold() { return vadRmsThreshold; }
		public void setVadRmsThreshold(double vadRmsThreshold) { this.vadRmsThreshold = vadRmsThreshold; }
		public String getWhisperCliBinary() { return whisperCliBinary; }
		public void setWhisperCliBinary(String whisperCliBinary) { this.whisperCliBinary = whisperCliBinary; }
		public String getWhisperModelPath() { return whisperModelPath; }
		public void setWhisperModelPath(String whisperModelPath) { this.whisperModelPath = whisperModelPath; }
		public String getPythonWhisperBin() { return pythonWhisperBin; }
		public void setPythonWhisperBin(String pythonWhisperBin) { this.pythonWhisperBin = pythonWhisperBin; }
		public String getWhisperModelName() { return whisperModelName; }
		public void setWhisperModelName(String whisperModelName) { this.whisperModelName = whisperModelName; }
		public int getTimeoutSeconds() { return timeoutSeconds; }
		public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
	}

	public static class Tts {
		private String cacheDir = System.getProperty("java.io.tmpdir") + "/neurodetect-voice-cache";
		private int maxMemoryEntries = 800;
		private int maxTextLength = 1200;
		private String englishVoice = "Rishi";
		private String hindiVoice = "Lekha";
		private String hinglishVoice = "Rishi";
		private int speechRateWpm = 165;
		private String piperBinary = "";
		private String piperEnModel = "";
		private String piperHiModel = "";
		private int timeoutSeconds = 25;

		public String getCacheDir() { return cacheDir; }
		public void setCacheDir(String cacheDir) { this.cacheDir = cacheDir; }
		public int getMaxMemoryEntries() { return maxMemoryEntries; }
		public void setMaxMemoryEntries(int maxMemoryEntries) { this.maxMemoryEntries = maxMemoryEntries; }
		public int getMaxTextLength() { return maxTextLength; }
		public void setMaxTextLength(int maxTextLength) { this.maxTextLength = maxTextLength; }
		public String getEnglishVoice() { return englishVoice; }
		public void setEnglishVoice(String englishVoice) { this.englishVoice = englishVoice; }
		public String getHindiVoice() { return hindiVoice; }
		public void setHindiVoice(String hindiVoice) { this.hindiVoice = hindiVoice; }
		public String getHinglishVoice() { return hinglishVoice; }
		public void setHinglishVoice(String hinglishVoice) { this.hinglishVoice = hinglishVoice; }
		public int getSpeechRateWpm() { return speechRateWpm; }
		public void setSpeechRateWpm(int speechRateWpm) { this.speechRateWpm = speechRateWpm; }
		public String getPiperBinary() { return piperBinary; }
		public void setPiperBinary(String piperBinary) { this.piperBinary = piperBinary; }
		public String getPiperEnModel() { return piperEnModel; }
		public void setPiperEnModel(String piperEnModel) { this.piperEnModel = piperEnModel; }
		public String getPiperHiModel() { return piperHiModel; }
		public void setPiperHiModel(String piperHiModel) { this.piperHiModel = piperHiModel; }
		public int getTimeoutSeconds() { return timeoutSeconds; }
		public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
	}
}
