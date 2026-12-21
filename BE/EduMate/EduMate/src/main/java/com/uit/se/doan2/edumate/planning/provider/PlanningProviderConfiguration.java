package com.uit.se.doan2.edumate.planning.provider;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;

final class PlanningProviderConfiguration {
    private PlanningProviderConfiguration() { }

    static boolean validProvider(String provider, String endpoint, String model) {
        return (provider.equals("openai") || provider.equals("ollama"))
                && !endpoint.isBlank() && !model.isBlank();
    }

    static String resolveEndpoint(String provider, String endpoint) {
        try {
            var uri = URI.create(endpoint);
            if (!validBaseUri(uri)) {
                return "";
            }
            String resolved = uri.normalize().toString();
            if (provider.equals("ollama") && (uri.getPath().isEmpty() || uri.getPath().equals("/"))) {
                resolved = resolved.replaceAll("/+$", "") + "/v1";
            }
            return resolved;
        } catch (IllegalArgumentException failure) {
            return "";
        }
    }

    private static boolean validBaseUri(URI uri) {
        boolean http = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
        return http && uri.getHost() != null && uri.getRawUserInfo() == null
                && uri.getRawQuery() == null && uri.getRawFragment() == null;
    }

    static String identity(String value) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static OpenAiChatModel chat(String provider, String endpoint, String model, String key, Instant deadline) {
        Duration remaining = Duration.between(Instant.now(), deadline);
        var options = options(provider, endpoint, model, key, remaining).build();
        return OpenAiChatModel.builder().options(options).build();
    }

    static OpenAiChatOptions.Builder options(String provider, String endpoint, String model, String key,
            Duration timeout) {
        if (!validProvider(provider, endpoint, model)) {
            throw new IllegalStateException("Planning provider unavailable");
        }
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalStateException("Planning compute deadline reached");
        }
        return OpenAiChatOptions.builder().baseUrl(endpoint).apiKey(key.isBlank() ? "unused" : key)
                .model(model).maxRetries(0).timeout(timeout);
    }
}
