package com.uit.se.doan2.edumate;

/** Guards test fixtures against configuration overrides and non-test databases. */
final class IsolatedTestDatasource {
    private IsolatedTestDatasource() { }

    static boolean isAllowed(String url) {
        return url != null && url.matches("jdbc:mysql://(127\\.0\\.0\\.1|localhost):[0-9]+/"
                + "(app_test|edumate_test)(\\?.*)?");
    }

    static void verify(String declared, String configured, String effective, String catalog) {
        verifyConfigured(declared, configured);
        if (!isAllowed(effective) || !endpoint(declared).equals(endpoint(effective))
                || !schema(declared).equals(catalog)) {
            throw new IllegalStateException("Refusing course fixture use outside the configured local test database");
        }
    }

    static void verifyConfigured(String declared, String configured) {
        if (!isAllowed(declared) || !isAllowed(configured)
                || !endpoint(declared).equals(endpoint(configured))) {
            throw new IllegalStateException("Refusing course test startup outside the configured local test database");
        }
    }

    private static String endpoint(String url) {
        return url.split("\\?", 2)[0];
    }

    private static String schema(String url) {
        return endpoint(url).substring(endpoint(url).lastIndexOf('/') + 1);
    }
}
