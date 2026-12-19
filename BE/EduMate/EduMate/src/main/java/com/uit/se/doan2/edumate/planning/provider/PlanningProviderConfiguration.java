package com.uit.se.doan2.edumate.planning.provider;

final class PlanningProviderConfiguration {
    private PlanningProviderConfiguration() { }

    static boolean validProvider(String provider, String endpoint, String model) {
        return (provider.equals("openai") || provider.equals("ollama"))
                && !endpoint.isBlank() && !model.isBlank();
    }

    static String resolveEndpoint(String provider, String endpoint) {
        if (provider.equals("ollama")) {
            var uri = java.net.URI.create(endpoint);
            if (uri.getPath() == null || uri.getPath().isEmpty() || uri.getPath().equals("/")) {
                endpoint = endpoint.replaceAll("/+$", "") + "/v1";
            }
        }
        return endpoint;
    }

}
