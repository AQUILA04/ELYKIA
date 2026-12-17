package com.optimize.elykia.ai.infrastructure.llm;


import com.optimize.elykia.ai.domain.AiBillingUnavailableException;
import com.optimize.elykia.ai.domain.AiProviderUnavailableException;
import com.google.genai.errors.ClientException;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResilientChatModelTest {

    private AiProperties.Retry retry;

    @BeforeEach
    void setUp() {
        retry = new AiProperties.Retry();
        retry.setMaxAttempts(3);
        retry.setInitialBackoffMs(1);
        retry.setBackoffMultiplier(1.0);
        retry.setMaxBackoffMs(1);
    }

    @Test
    void retriesUntilTheProviderRecovers() {
        AtomicInteger calls = new AtomicInteger();
        ChatResponse expected = new ChatResponse(List.of());
        ChatModel delegate = prompt -> {
            if (calls.incrementAndGet() < 3) {
                throw resourceExhausted();
            }
            return expected;
        };

        ChatResponse actual = new ResilientChatModel(delegate, retry).call(new Prompt("ping"));

        assertSame(expected, actual);
        assertEquals(3, calls.get());
    }

    @Test
    void reportsProviderUnavailableOnceAttemptsAreExhausted() {
        AtomicInteger calls = new AtomicInteger();
        ChatModel delegate = prompt -> {
            calls.incrementAndGet();
            throw new RuntimeException("Failed to generate content", resourceExhausted());
        };

        ResilientChatModel model = new ResilientChatModel(delegate, retry);
        Prompt prompt = new Prompt("ping");

        AiProviderUnavailableException thrown =
                assertThrows(AiProviderUnavailableException.class, () -> model.call(prompt));

        assertEquals(ResilientChatModel.UNAVAILABLE_MESSAGE, thrown.getMessage());
        assertEquals(3, calls.get());
    }

    @Test
    void doesNotRetryNonThrottleFailures() {
        AtomicInteger calls = new AtomicInteger();
        ChatModel delegate = prompt -> {
            calls.incrementAndGet();
            throw new ClientException(400, "INVALID_ARGUMENT", "bad prompt");
        };

        ResilientChatModel model = new ResilientChatModel(delegate, retry);
        Prompt prompt = new Prompt("ping");

        assertThrows(ClientException.class, () -> model.call(prompt));
        assertEquals(1, calls.get());
    }

    @Test
    void reportsBillingDenialWithoutRetrying() {
        AtomicInteger calls = new AtomicInteger();
        ChatModel delegate = prompt -> {
            calls.incrementAndGet();
            throw new RuntimeException("Failed to generate content", permissionDenied(
                    "PERMISSION_DENIED: Lightning dunning decision is deny for project: projects/945841165645"));
        };

        ResilientChatModel model = new ResilientChatModel(delegate, retry);
        Prompt prompt = new Prompt("ping");

        AiBillingUnavailableException thrown =
                assertThrows(AiBillingUnavailableException.class, () -> model.call(prompt));

        assertEquals(ResilientChatModel.BILLING_MESSAGE, thrown.getMessage());
        assertEquals(1, calls.get());
    }

    @Test
    void keepsOtherPermissionDeniedFailuresAsIs() {
        AtomicInteger calls = new AtomicInteger();
        ChatModel delegate = prompt -> {
            calls.incrementAndGet();
            throw new RuntimeException("Failed to generate content", permissionDenied(
                    "PERMISSION_DENIED: Agent Platform API has not been used in project elykia-503006"));
        };

        ResilientChatModel model = new ResilientChatModel(delegate, retry);
        Prompt prompt = new Prompt("ping");

        RuntimeException thrown = assertThrows(RuntimeException.class, () -> model.call(prompt));

        assertInstanceOf(ClientException.class, thrown.getCause());
        assertEquals(1, calls.get());
    }

    @Test
    void delegatesStreaming() {
        ChatResponse expected = new ChatResponse(List.of());
        ChatModel delegate = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                return Flux.just(expected);
            }
        };

        List<ChatResponse> responses =
                new ResilientChatModel(delegate, retry).stream(new Prompt("ping")).collectList().block();

        assertEquals(List.of(expected), responses);
    }

    private static ClientException resourceExhausted() {
        return new ClientException(429, "RESOURCE_EXHAUSTED", "quota exceeded");
    }

    private static ClientException permissionDenied(String message) {
        return new ClientException(403, "PERMISSION_DENIED", message);
    }

    @org.junit.jupiter.api.Test
    void streamIsNotReplayedOnceTextHasBeenEmitted() {
        var delegate = org.mockito.Mockito.mock(org.springframework.ai.chat.model.ChatModel.class);
        var subscriptions = new java.util.concurrent.atomic.AtomicInteger();
        var chunk = new org.springframework.ai.chat.model.ChatResponse(java.util.List.of());
        org.mockito.Mockito.when(delegate.stream(org.mockito.ArgumentMatchers.any(
                        org.springframework.ai.chat.prompt.Prompt.class)))
                .thenReturn(reactor.core.publisher.Flux.defer(() -> {
                    subscriptions.incrementAndGet();
                    return reactor.core.publisher.Flux.concat(reactor.core.publisher.Flux.just(chunk),
                            reactor.core.publisher.Flux.error(
                                    new org.springframework.ai.retry.TransientAiException("coupure")));
                }));
        var model = new ResilientChatModel(delegate,
                new com.optimize.elykia.ai.infrastructure.config.AiProperties.Retry());

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> model.stream(new org.springframework.ai.chat.prompt.Prompt("ping")).collectList().block());
        org.junit.jupiter.api.Assertions.assertEquals(1, subscriptions.get());
    }
}
