package org.hcc.nextai;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

public final class DesktopCliBridgeValidator {
    private static final Set<String> ALLOWED_HOSTS = Set.of(
            "localhost",
            "127.0.0.1",
            "[::1]",
            "host.docker.internal"
    );
    private static final String REQUIRED_PATH = "/v1/execute";

    private DesktopCliBridgeValidator() {
    }

    public static boolean isDesktopCliConfigured(String bridgeUrl, boolean hasBridgeAccessToken) {
        if (!hasBridgeAccessToken || bridgeUrl == null || bridgeUrl.isBlank()) {
            return false;
        }
        if (!bridgeUrl.equals(bridgeUrl.strip())
                || bridgeUrl.contains("?")
                || bridgeUrl.contains("#")) {
            return false;
        }

        final URI uri;
        try {
            uri = new URI(bridgeUrl);
        } catch (URISyntaxException e) {
            return false;
        }

        if (!"http".equalsIgnoreCase(uri.getScheme())) {
            return false;
        }
        if (uri.getRawUserInfo() != null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null) {
            return false;
        }

        String host = uri.getHost();
        int port = uri.getPort();
        String rawAuthority = uri.getRawAuthority();
        if (host == null || port < 1 || port > 65535 || rawAuthority == null) {
            return false;
        }
        if (!ALLOWED_HOSTS.contains(host.toLowerCase(Locale.ROOT))) {
            return false;
        }
        if (!rawAuthority.equalsIgnoreCase(host + ":" + port)) {
            return false;
        }

        String rawPath = uri.getRawPath();
        if (rawPath == null
                || !rawPath.equals(REQUIRED_PATH)
                || rawPath.contains("//")
                || rawPath.contains("%")) {
            return false;
        }
        return rawPath.equals(uri.normalize().getRawPath());
    }
}
