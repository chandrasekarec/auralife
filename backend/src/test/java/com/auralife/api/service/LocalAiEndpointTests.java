package com.auralife.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class LocalAiEndpointTests {
    @Test
    void acceptsLoopbackHttpEndpoints() {
        assertEquals(
            "http://127.0.0.1:11434",
            LocalAiEndpoint.requireLoopbackHttp("http://127.0.0.1:11434")
        );
        assertEquals(
            "http://[::1]:8178",
            LocalAiEndpoint.requireLoopbackHttp("http://[::1]:8178")
        );
    }

    @Test
    void rejectsRemoteAndHttpsEndpoints() {
        assertThrows(
            IllegalArgumentException.class,
            () -> LocalAiEndpoint.requireLoopbackHttp("https://127.0.0.1:11434")
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> LocalAiEndpoint.requireLoopbackHttp("http://ollama.example:11434")
        );
    }

    @Test
    void rejectsOllamaCloudModelTags() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new OllamaVoiceFieldExtractor(
                null, null, true, "http://127.0.0.1:11434", "qwen3:0.6b-cloud", Duration.ofSeconds(1)
            )
        );
    }
}
