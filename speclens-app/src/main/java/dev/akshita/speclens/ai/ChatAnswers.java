package dev.akshita.speclens.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

/**
 * Reads the answer text from a chat response. If Gemini stopped for any reason other than
 * finishing normally (e.g. MAX_TOKENS: it hit the output cap), it logs a warning, because the
 * answer may end mid-sentence and the cause is otherwise invisible.
 */
public final class ChatAnswers {

	private static final Logger log = LoggerFactory.getLogger(ChatAnswers.class);

	private ChatAnswers() {
	}

	public static String text(ChatResponse response) {
		Generation result = response == null ? null : response.getResult();
		if (result == null) {
			return null;
		}
		String finishReason = result.getMetadata().getFinishReason();
		if (finishReason != null && !"STOP".equalsIgnoreCase(finishReason)) {
			log.warn("Model stopped early (finish reason {}); the answer may be cut off", finishReason);
		}
		return result.getOutput().getText();
	}

}
