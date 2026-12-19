package dev.flags.nationality;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Looks up the country for an IP address over plain HTTP, using only the JDK's
 * built-in HttpClient (no extra dependency needed in the plugin jar).
 *
 * This is intentionally a hand-rolled JSON reader for the ~4 fields we need, so the
 * plugin doesn't have to shade a JSON library. If you swap providers and need real
 * JSON parsing, add a library and shade it instead of extending the regex here.
 */
public final class GeoLookupService {

    private static final Pattern STATUS = Pattern.compile("\"status\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern COUNTRY_CODE = Pattern.compile("\"countryCode\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern COUNTRY_NAME = Pattern.compile("\"country\"\\s*:\\s*\"([^\"]*)\"");

    private final HttpClient client;
    private final String providerUrlTemplate;
    private final Duration timeout;
    private final Logger logger;
    private final boolean debug;

    // Simple sliding-window limiter: free ip-api.com is ~45 req/min per source IP.
    private final int maxPerWindow = 40;
    private final long windowMillis = 60_000L;
    private final Deque<Long> recentCalls = new ArrayDeque<>();
    private final Object limiterLock = new Object();

    public GeoLookupService(String providerUrlTemplate, int timeoutMs, Logger logger, boolean debug) {
        this.providerUrlTemplate = providerUrlTemplate;
        this.timeout = Duration.ofMillis(Math.max(1000, timeoutMs));
        this.logger = logger;
        this.debug = debug;
        this.client = HttpClient.newBuilder()
                .connectTimeout(this.timeout)
                .build();
    }

    public static boolean isPublicAddress(InetAddress address) {
        return !(address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress());
    }

    /**
     * Runs the HTTP call on the given executor and completes the future with a
     * fallback CountryInfo instead of throwing, so callers never need a try/catch.
     */
    public CompletableFuture<CountryInfo> lookup(String ip, Executor executor, String fallbackCode, String fallbackName) {
        return CompletableFuture.supplyAsync(() -> doLookup(ip, fallbackCode, fallbackName), executor);
    }

    private CountryInfo doLookup(String ip, String fallbackCode, String fallbackName) {
        if (!awaitRateLimitSlot()) {
            return CountryInfo.fallback(fallbackCode, fallbackName);
        }
        try {
            String url = providerUrlTemplate.replace("%ip%", ip);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(timeout)
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                if (debug) {
                    logger.warning("[NationalityFlags] Geo lookup for " + ip + " returned HTTP " + response.statusCode());
                }
                return CountryInfo.fallback(fallbackCode, fallbackName);
            }
            String body = response.body();
            Matcher statusMatcher = STATUS.matcher(body);
            if (!statusMatcher.find() || !"success".equalsIgnoreCase(statusMatcher.group(1))) {
                if (debug) {
                    logger.warning("[NationalityFlags] Geo lookup for " + ip + " did not succeed: " + body);
                }
                return CountryInfo.fallback(fallbackCode, fallbackName);
            }
            Matcher codeMatcher = COUNTRY_CODE.matcher(body);
            Matcher nameMatcher = COUNTRY_NAME.matcher(body);
            String code = codeMatcher.find() ? codeMatcher.group(1) : fallbackCode;
            String name = nameMatcher.find() ? nameMatcher.group(1) : fallbackName;
            if (code.isBlank()) {
                return CountryInfo.fallback(fallbackCode, fallbackName);
            }
            return CountryInfo.of(code.toUpperCase(java.util.Locale.ROOT), name);
        } catch (Exception ex) {
            if (debug) {
                logger.log(Level.WARNING, "[NationalityFlags] Geo lookup for " + ip + " failed", ex);
            }
            return CountryInfo.fallback(fallbackCode, fallbackName);
        }
    }

    /** Blocks (on the calling async thread, never the main thread) until a slot frees up, or gives up after one window. */
    private boolean awaitRateLimitSlot() {
        long deadline = System.currentTimeMillis() + windowMillis;
        while (System.currentTimeMillis() < deadline) {
            synchronized (limiterLock) {
                long now = System.currentTimeMillis();
                while (!recentCalls.isEmpty() && now - recentCalls.peekFirst() > windowMillis) {
                    recentCalls.pollFirst();
                }
                if (recentCalls.size() < maxPerWindow) {
                    recentCalls.addLast(now);
                    return true;
                }
            }
            try {
                Thread.sleep(250);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }
}
