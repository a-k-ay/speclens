package dev.akshita.speclens.ai;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

/**
 * Reads the full answer text from a chat response.
 * <p>
 * Gemini can split one reply into several parts, and Spring AI's Google GenAI model turns each
 * part into its own {@link Generation}. {@code ChatResponse.getResult()}, and with it
 * {@code ChatClient...content()} and {@code .entity()}, return only the first one, so the rest
 * of the reply was silently lost (answers ending after "Based on", half a JSON object). This
 * joins the text of every generation, in order.
 * <p>
 * It also logs a warning if Gemini stopped for any reason other than finishing normally
 * (e.g. MAX_TOKENS), because the answer may then end mid-sentence.
 */
public final class ChatAnswers {

	private static final Logger log = LoggerFactory.getLogger(ChatAnswers.class);

	private ChatAnswers() {
	}

	public static String text(ChatResponse response) {
		List<Generation> results = response == null ? List.of() : response.getResults();
		StringBuilder text = new StringBuilder();
		for (Generation result : results) {
			String finishReason = result.getMetadata().getFinishReason();
			if (finishReason != null && !"STOP".equalsIgnoreCase(finishReason)) {
				log.warn("Model stopped early (finish reason {}); the answer may be cut off", finishReason);
			}
			String part = result.getOutput().getText();
			if (part != null) {
				text.append(part);
			}
		}
		return text.isEmpty() ? null : text.toString();
	}

}
