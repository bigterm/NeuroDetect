package in.neurodetect.conversation.transcription;

import in.neurodetect.conversation.transcription.SttModels.SttRequest;
import in.neurodetect.conversation.transcription.SttModels.SttResponse;

public interface SttClient {

	SttResponse transcribe(SttRequest request);
}

