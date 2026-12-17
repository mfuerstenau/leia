package io.github.mfuerstenau.leia.client.update;

import io.github.mfuerstenau.leia.protocol.app.update.UpdateInfo;
import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The one request for the latest release (ADR 0171): a GET of GitHub's latest release of leia, with
 * leia's version as the {@code User-Agent} and nothing else, once, without a retry. Its outcome is
 * logged at INFO whatever it is, a newer release, none or a failure; a failure is nothing else: it
 * finds nothing.
 */
public final class UpdateCheck {

    private static final Logger LOG = Logger.getLogger(UpdateCheck.class.getName());

    /** The latest release of leia on GitHub, which leaves out drafts and pre-releases. */
    public static final URI DEFAULT_URI = URI.create("https://api.github.com/repos/mfuerstenau/leia/releases/latest");

    /** Names the URL to ask instead; an empty one turns the check off. */
    public static final String URL_PROPERTY = "leia.update.url";

    /** How long the connection and the answer may take, each. */
    public static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static final Pattern VERSION = Pattern.compile("(\\d+(?:\\.\\d+)*)");

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final @Nullable URI uri;
    private final Duration timeout;

    /**
     * @param uri what to ask; null never asks
     * @param timeout how long the connection and the answer may take, each
     */
    public UpdateCheck(@Nullable URI uri, Duration timeout) {
        this.uri = uri;
        this.timeout = timeout;
    }

    /** As {@code -Dleia.update.url} says, else GitHub's. */
    public static UpdateCheck fromProperties() {
        return new UpdateCheck(uri(System.getProperty(URL_PROPERTY)).orElse(null), TIMEOUT);
    }

    /** One that never asks. */
    public static UpdateCheck off() {
        return new UpdateCheck(null, TIMEOUT);
    }

    /** Whether it asks at all. */
    public boolean enabled() {
        return uri != null;
    }

    /** The URI of {@code property}: GitHub's without one, none for a blank one or one that isn't a URI. */
    static Optional<URI> uri(@Nullable String property) {
        if (property == null) {
            return Optional.of(DEFAULT_URI);
        }
        if (property.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new URI(property.strip()));
        } catch (URISyntaxException e) {
            LOG.warning(() -> "-D" + URL_PROPERTY + " is no URI, so no update check: " + property);
            return Optional.empty();
        }
    }

    /**
     * The latest release, if it is newer than {@code current}. Never throws: any failure, and a
     * {@code current} without a version, finds nothing.
     */
    public Optional<UpdateInfo> newer(String current) {
        URI target = uri;
        Optional<int[]> running = version(current);
        if (target == null) {
            LOG.info(() -> "Update check: off, -D" + URL_PROPERTY + " is empty");
            return Optional.empty();
        }
        if (running.isEmpty()) {
            LOG.info(() -> "Update check: skipped, " + current + " is no version");
            return Optional.empty();
        }
        LOG.info(() -> "Update check: asking " + target + " for a release newer than " + current);
        try {
            Optional<UpdateInfo> latest = latest(target, current);
            if (latest.isEmpty()) {
                return Optional.empty();
            }
            Optional<int[]> released = version(latest.get().version());
            if (released.isPresent() && newer(released.get(), running.get())) {
                LOG.info(() -> "Update check: a newer release, leia "
                        + latest.get().version() + ", " + latest.get().url());
                return latest;
            }
            LOG.info(() -> "Update check: up to date, the latest release is "
                    + latest.get().version() + ", this is " + current);
            return Optional.empty();
        } catch (IOException | RuntimeException e) {
            LOG.info(() -> "Update check: failed, " + e);
            LOG.log(Level.FINE, e, () -> "The update check's failure, asking " + target);
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.info("Update check: failed, interrupted");
            return Optional.empty();
        }
    }

    private Optional<UpdateInfo> latest(URI target, String current) throws IOException, InterruptedException {
        HttpClient.Builder builder =
                HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NORMAL);
        // -Djava.net.useSystemProxies=true makes it the system's.
        ProxySelector proxies = ProxySelector.getDefault();
        if (proxies != null) {
            builder.proxy(proxies);
        }
        try (HttpClient client = builder.build()) {
            HttpRequest request = HttpRequest.newBuilder(target)
                    .timeout(timeout)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "leia/" + current)
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                LOG.info(() -> "Update check: failed, HTTP " + response.statusCode() + " from " + target);
                return Optional.empty();
            }
            return release(response.body());
        }
    }

    /** The release of GitHub's answer: its tag's version and its page. */
    private static Optional<UpdateInfo> release(String body) {
        JsonNode node;
        try {
            node = MAPPER.readTree(body);
        } catch (JacksonException e) {
            LOG.info(() -> "Update check: failed, the answer is no JSON: " + e.getMessage());
            return Optional.empty();
        }
        String tag = node.path("tag_name").asString("");
        String url = node.path("html_url").asString("");
        Optional<int[]> version = version(tag);
        if (version.isEmpty() || !(url.startsWith("https://") || url.startsWith("http://"))) {
            LOG.info(() -> "Update check: failed, the answer is no release: tag " + tag + ", URL " + url);
            return Optional.empty();
        }
        Matcher matcher = VERSION.matcher(tag);
        matcher.find();
        return Optional.of(new UpdateInfo(matcher.group(1), url));
    }

    /**
     * The numbers of the first version in {@code text}, such as {@code [1, 2, 2]} of {@code
     * release/v1.2.2} or {@code 1.2.2-SNAPSHOT}; none without one.
     */
    static Optional<int[]> version(String text) {
        Matcher matcher = VERSION.matcher(text);
        if (!matcher.find()) {
            return Optional.empty();
        }
        List<Integer> parts = new ArrayList<>();
        for (String part : matcher.group(1).split("\\.", -1)) {
            try {
                parts.add(Integer.parseInt(part));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
        return Optional.of(parts.stream().mapToInt(Integer::intValue).toArray());
    }

    /** Whether {@code a} is newer than {@code b}, a missing part being 0. */
    static boolean newer(int[] a, int[] b) {
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) {
                return x > y;
            }
        }
        return false;
    }
}
