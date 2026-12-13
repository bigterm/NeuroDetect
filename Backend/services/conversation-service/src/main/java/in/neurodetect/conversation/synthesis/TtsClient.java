package in.neurodetect.conversation.synthesis;

import in.neurodetect.conversation.synthesis.TtsModels.TtsAudio;
import in.neurodetect.conversation.synthesis.TtsModels.TtsRequest;

public interface TtsClient {

	TtsAudio synthesize(TtsRequest request);
}

