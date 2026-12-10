package com.auralife.api.service;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

final class LocalAiEndpoint {
    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "::1");

    private LocalAiEndpoint() {
    }

    static String requireLoopbackHttp(String value) {
        URI uri = URI.create(value);
        String host = uri.getHost();
        if (!"http".equalsIgnoreCase(uri.getScheme())
            || host == null
            || !LOOPBACK_HOSTS.contains(host.replace("[", "").replace("]", "").toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Local AI endpoints must use HTTP on a loopback address.");
        }
        return value;
    }
}
