package in.neurodetect.conversation.llm;

import in.neurodetect.conversation.llm.OllamaModels.ChatRequest;
import in.neurodetect.conversation.llm.OllamaModels.ChatResponse;

public interface OllamaClient {

	ChatResponse chat(ChatRequest request);

	boolean isAvailable();
}
