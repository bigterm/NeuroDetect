package in.neurodetect.conversation.llm;

import java.util.List;

public final class OllamaModels {

	private OllamaModels() {
	}

	public record ChatRequest(
			String model,
			List<ChatMessage> messages,
			boolean stream,
			Object format,
			ChatOptions options,
			Boolean think) {

		public ChatRequest(
				String model,
				List<ChatMessage> messages,
				boolean stream,
				Object format,
				ChatOptions options) {
			this(model, messages, stream, format, options, false);
		}
	}

	public record ChatMessage(
			String role,
			String content,
			String thinking) {

		public ChatMessage(String role, String content) {
			this(role, content, null);
		}

		public static ChatMessage system(String content) {
			return new ChatMessage("system", content);
		}

		public static ChatMessage user(String content) {
			return new ChatMessage("user", content);
		}

		public static ChatMessage assistant(String content) {
			return new ChatMessage("assistant", content);
		}
	}

	public record ChatOptions(
			Double temperature,
			Integer num_predict,
			Double top_p) {
	}

	public record ChatResponse(
			String model,
			ChatMessage message,
			boolean done,
			Long total_duration,
			Long load_duration,
			Long prompt_eval_duration,
			Long eval_duration,
			Integer eval_count) {

		public static ChatResponse text(String model, String content) {
			return new ChatResponse(model, ChatMessage.assistant(content), true, null, null, null, null, null);
		}
	}

	public record ModelInterpretationDto(
			String interpretationType,
			String candidateOptionCode,
			String detectedLanguage,
			String clarificationText,
			String command) {
	}
}
