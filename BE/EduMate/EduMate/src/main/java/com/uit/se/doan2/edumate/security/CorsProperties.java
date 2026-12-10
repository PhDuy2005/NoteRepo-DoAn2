package com.uit.se.doan2.edumate.security;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.cors")
public record CorsProperties(List<String> allowedOrigins) {
    public CorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : allowedOrigins.stream()
                .filter(origin -> !origin.isBlank()).toList();
        for (String origin : allowedOrigins) {
            validateOrigin(origin);
        }
    }

    private static void validateOrigin(String origin) {
        try {
            URI uri = new URI(origin);
            if (!validAuthority(uri) || hasExtraComponents(uri) || origin.contains("*")) {
                throw new IllegalArgumentException("CORS requires exact HTTP origins without paths or wildcards");
            }
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("CORS origin is malformed");
        }
    }

    private static boolean validAuthority(URI uri) {
        return ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                && uri.getHost() != null && uri.getRawUserInfo() == null && uri.getPort() <= 65535;
    }

    private static boolean hasExtraComponents(URI uri) {
        return uri.getRawQuery() != null || uri.getRawFragment() != null
                || (uri.getRawPath() != null && !uri.getRawPath().isEmpty());
    }
}
