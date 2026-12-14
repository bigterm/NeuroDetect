package in.neurodetect.voice.stt;

import java.nio.file.Path;

public interface SttEngine {

	SttDtos.RawTranscription transcribeWav(Path wav16kMonoPath, String languageHint);
}
