package com.example.cafemanagementsystem.domains.menu.service;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
class CatalogImageKeys {
    private static final Pattern PREFIX = Pattern.compile("[a-zA-Z0-9_-]+(?:/[a-zA-Z0-9_-]+)*");
    private static final Pattern FILENAME = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(?:jpg|png|webp)");
    private static final Pattern CATALOG_PATH = Pattern.compile(
            "/(catalog/(?:team|local|verification)/(?:[a-zA-Z0-9_-]+/)*" + FILENAME.pattern() + ")$");
    private final CatalogImageConfiguration.Settings settings;
    private final Environment environment;
    private final String baseUrl;

    CatalogImageKeys(CatalogImageConfiguration.Settings settings, Environment environment) {
        this.settings = settings;
        this.environment = environment;
        this.baseUrl = settings.publicBaseUrl().replaceFirst("/+$", "");
    }

    String bucket() { return settings.bucket(); }

    String newKey(String extension) {
        return settings.prefix() + "/" + UUID.randomUUID() + "." + extension;
    }

    String urlForKey(String key) {
        if (bucket().isBlank() || !ownsKey(key)) throw new IllegalStateException("Check catalog image bucket and prefix");
        URI uri = URI.create(baseUrl + "/" + key);
        String url = uri.toASCIIString();
        if (!isHttp(uri) || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null || url.length() > 255) {
            throw new IllegalStateException("Check catalog image public base URL");
        }
        return url;
    }

    boolean ownsKey(String key) {
        String prefix = settings.prefix() + "/";
        return PREFIX.matcher(settings.prefix()).matches() && key != null && key.startsWith(prefix)
                && FILENAME.matcher(key.substring(prefix.length())).matches();
    }

    Optional<String> keyForUrl(String url) {
        return pathForUrl(url).flatMap(path -> {
            // Old CDN aliases can serve the same bucket. Match the whole prefix and generated filename.
            int offset = path.lastIndexOf("/" + settings.prefix() + "/");
            return offset < 0 ? Optional.empty() : Optional.of(path.substring(offset + 1)).filter(this::ownsKey);
        });
    }

    boolean isForeignCatalogUrl(String url) {
        return pathForUrl(url).map(path -> {
            var match = CATALOG_PATH.matcher(path);
            return match.find() && !ownsKey(match.group(1));
        }).orElse(false);
    }

    private Optional<String> pathForUrl(String url) {
        if (url == null || bucket().isBlank()) return Optional.empty();
        try {
            URI uri = URI.create(url);
            if (!isHttp(uri)) return Optional.empty();
            return Optional.of(new URI(null, null, uri.getPath(), null).normalize().getPath());
        } catch (IllegalArgumentException | java.net.URISyntaxException invalid) {
            return Optional.empty();
        }
    }

    private static boolean isHttp(URI uri) {
        return uri.getHost() != null && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
    }

    boolean canSweep() {
        String prefix = settings.prefix();
        try {
            urlForKey(prefix + "/00000000-0000-0000-0000-000000000000.jpg");
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            return false;
        }
        if (environment.matchesProfiles("local")) {
            return prefix.equals("catalog/local") || prefix.startsWith("catalog/local/") || prefix.startsWith("catalog/verification/");
        }
        return prefix.equals("catalog/team") || prefix.startsWith("catalog/team/");
    }

    // Independent in-memory databases can share the historical flat local prefix.
    boolean canDiscover() { return canSweep() && !settings.prefix().equals("catalog/local"); }
}
