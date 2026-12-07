package dev.akshita.speclens.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

class ChatAnswersTest {

	@Test
	void returnsTheTextWhenTheModelFinishedNormally() {
		assertThat(ChatAnswers.text(response("Invoices within 48 hours [S1].", "STOP")))
				.isEqualTo("Invoices within 48 hours [S1].");
	}

	@Test
	void stillReturnsTheTextWhenTheModelHitTheTokenCap() {
		// The cut-off text is passed on (the grounding checks still apply); ChatAnswers only logs it.
		assertThat(ChatAnswers.text(response("Invoices are still", "MAX_TOKENS"))).isEqualTo("Invoices are still");
	}

	@Test
	void joinsAReplyThatGeminiSplitIntoSeveralParts() {
		// Seen live: Spring AI makes one Generation per part, and getResult() returned only "Based on".
		ChatResponse split = new ChatResponse(List.of(
				generation("Based on", "STOP"),
				generation(" CR-003, invoices are due within 48 hours [S1].", "STOP")));

		assertThat(split.getResult().getOutput().getText()).isEqualTo("Based on");
		assertThat(ChatAnswers.text(split)).isEqualTo("Based on CR-003, invoices are due within 48 hours [S1].");
	}

	@Test
	void returnsNullForAnEmptyResponse() {
		assertThat(ChatAnswers.text(null)).isNull();
		assertThat(ChatAnswers.text(new ChatResponse(List.of()))).isNull();
	}

	private static ChatResponse response(String text, String finishReason) {
		return new ChatResponse(List.of(generation(text, finishReason)));
	}

	private static Generation generation(String text, String finishReason) {
		ChatGenerationMetadata metadata = ChatGenerationMetadata.builder().finishReason(finishReason).build();
		return new Generation(new AssistantMessage(text), metadata);
	}

}
