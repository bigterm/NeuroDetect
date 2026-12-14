package in.neurodetect.voice;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import in.neurodetect.voice.stt.SttDtos;
import in.neurodetect.voice.stt.SttEngine;
import in.neurodetect.voice.tts.TtsEngine;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class VoiceServiceContractTests {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private SttEngine sttEngine;

	@MockitoBean
	private TtsEngine ttsEngine;

	@Test
	void synthesizeReturnsValidWavAndRequiredContractHeadersWithCacheHitOnSecondCall() throws Exception {
		byte[] wav = sampleWav(1.0, 4000);
		when(ttsEngine.voiceKeyFor("hi")).thenReturn("macos-Lekha-165");
		when(ttsEngine.synthesizeWav(anyString(), anyString()))
				.thenReturn(new TtsEngine.RawSynthesis(wav, "java-voice-lekha-hi", 0.12));

		String body = """
				{"text":"क्या आपका बच्चा नाम पुकारने पर देखता है?","language":"hi","synthesisRequestId":"req-1"}
				""";

		mockMvc.perform(post("/synthesize")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "audio/wav"))
				.andExpect(header().string("X-TTS-Model", "java-voice-lekha-hi"))
				.andExpect(header().string("X-TTS-Language", "hi"))
				.andExpect(header().exists("X-TTS-Duration-Seconds"))
				.andExpect(header().exists("X-TTS-Inference-Seconds"))
				.andExpect(header().string("X-TTS-Cache", "MISS"));

		mockMvc.perform(post("/synthesize")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andExpect(header().string("X-TTS-Cache", "HIT"));
	}

	@Test
	void transcribeValidatesSpeechRunsGuardrailsAndReturnsContractJson() throws Exception {
		byte[] speechWav = sampleWav(1.0, 5000);
		when(sttEngine.transcribeWav(any(), anyString()))
				.thenReturn(new SttDtos.RawTranscription("Haan aksar aisa hota hai", "hi-Latn", "faster-whisper-small", 0.35));

		MockMultipartFile file = new MockMultipartFile("audio", "answer.wav", "audio/wav", speechWav);

		mockMvc.perform(multipart("/transcribe")
						.file(file)
						.param("clientRequestId", "req-stt-1")
						.param("languageHint", "hi-Latn"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.transcriptionRequestId").value("req-stt-1"))
				.andExpect(jsonPath("$.status").value("TRANSCRIBED"))
				.andExpect(jsonPath("$.text").value("Haan aksar aisa hota hai"))
				.andExpect(jsonPath("$.detectedLanguage").value("hi-Latn"))
				.andExpect(jsonPath("$.requiresUserConfirmation").value(true));
	}

	@Test
	void transcribeRejectsSilentAudioBeforeInvokingSttEngine() throws Exception {
		byte[] silentWav = sampleWav(1.0, 0);
		MockMultipartFile file = new MockMultipartFile("audio", "silence.wav", "audio/wav", silentWav);

		mockMvc.perform(multipart("/transcribe")
						.file(file)
						.param("clientRequestId", "req-silent")
						.param("languageHint", "en"))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.code").value("NO_SPEECH_DETECTED"));
	}

	private static byte[] sampleWav(double seconds, int amplitude) {
		int sampleRate = 16000;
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
