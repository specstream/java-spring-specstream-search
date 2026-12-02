package ai.specstream;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Client for SpecStream, the live web data engine, on Java 21's {@code java.net.http.HttpClient} with no dependency.
 *
 * <p>One key answers SpecStream's own Search and Extract APIs and the drop-in routes that speak Google Custom Search,
 * Bing Web Search v7, Tavily and Exa in their own request and reply shapes.
 *
 * <pre>{@code
 * SpecStream ss = SpecStream.fromEnv();                       // reads SPECSTREAM_API_KEY
 * var res = ss.webSearch("EU AI Act guidance", 10);            // GET  /v1/web-search, fast tier
 * var pages = ss.extract(List.of("https://openjdk.org/"));     // POST /v1/extract, Markdown
 * var cse = ss.googleCse("best crm", 10);                      // GET  /customsearch/v1
 * }</pre>
 *
 * <p>{@link #dialects()} and {@link #findLists(String, int)} need no key and cost nothing. The client is thread safe;
 * build one and share it (a Spring {@code @Bean} works).
 */
public final class SpecStream {
    /** SpecStream's API address. Every route hangs off it. */
    public static final String DEFAULT_BASE_URL = "https://api.specstream.ai";

    private static final String USER_AGENT = "java-spring-specstream-search/1.0";

    private final String apiKey;
    private final String baseUrl;
    private final HttpClient http;

    public SpecStream(String apiKey) {
        this(apiKey, DEFAULT_BASE_URL, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build());
    }

    public SpecStream(String apiKey, String baseUrl, HttpClient http) {
        this.apiKey = apiKey == null ? "" : apiKey;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.http = http;
    }

    /** Reads SPECSTREAM_API_KEY. Create a key under Agents & API at https://specstream.ai/workspace. */
    public static SpecStream fromEnv() {
        return new SpecStream(System.getenv("SPECSTREAM_API_KEY"));
    }

    public boolean hasKey() {
        return !apiKey.isEmpty();
    }

    public String baseUrl() {
        return baseUrl;
    }

    /** Any reply outside 2xx. {@link #body} holds the reply as the route sent it, in that route's own error shape. */
    public static final class ApiException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        public final int status;
        public final String body;

        public ApiException(int status, String body) {
            super("HTTP " + status + ": " + (body.length() > 300 ? body.substring(0, 300) : body));
            this.status = status;
            this.body = body;
        }
    }

    /** Thrown by a keyed call when the client has no key. */
    public static final class NoKeyException extends IllegalStateException {
        private static final long serialVersionUID = 1L;
        public NoKeyException() {
            super("Set SPECSTREAM_API_KEY: create a key under Agents & API at https://specstream.ai/workspace");
        }
    }

    public record Source(String title, String url, String snippet, String published) {}

    public record Page(String url, String status, String title, String published, String text) {}

    public record Item(String title, String link, String snippet) {}

    public record Dialect(String id, String name, String kind, String replaces, String curl) {}

    public record ReadyList(String page, String title, String family, long rows, double priceUsd) {}

    /** GET /v1/web-search on the fast tier: $1 per 1,000 searches of up to num results. */
    public List<Source> webSearch(String q, int num) {
        Object reply = get("/v1/web-search", Map.of("q", q, "num", String.valueOf(num), "speed", "fast"), bearer());
        List<Source> out = new ArrayList<>();
        for (var s : Json.objs(Json.obj(reply, "data"), "sources")) {
            out.add(new Source(Json.str(s, "title"), Json.str(s, "url"), Json.str(s, "snippet"), Json.str(s, "published")));
        }
        return out;
    }

    /** POST /v1/extract: the main text of 1 to 20 pages as Markdown, $0.80 per 1,000 pages. */
    public List<Page> extract(List<String> urls) {
        Object reply = post("/v1/extract", Map.of("urls", urls, "format", "markdown"), bearer());
        List<Page> out = new ArrayList<>();
        for (var p : Json.objs(Json.obj(reply, "data"), "results")) {
            out.add(new Page(Json.str(p, "url"), Json.str(p, "status"), Json.str(p, "title"), Json.str(p, "published"), Json.str(p, "text")));
        }
        return out;
    }

    /** GET /customsearch/v1, the Google Custom Search JSON API shape. The key goes in the address as key=. */
    public List<Item> googleCse(String q, int num) {
        Object reply = get("/customsearch/v1", Map.of("key", key(), "q", q, "num", String.valueOf(num)), Map.of());
        List<Item> out = new ArrayList<>();
        for (var it : Json.objs(reply, "items")) out.add(new Item(Json.str(it, "title"), Json.str(it, "link"), Json.str(it, "snippet")));
        return out;
    }

    /** GET /v7.0/search, the Bing Web Search API v7 shape, keyed by Ocp-Apim-Subscription-Key. */
    public List<Item> bing(String q, int count) {
        Object reply = get("/v7.0/search", Map.of("q", q, "count", String.valueOf(count)), Map.of("Ocp-Apim-Subscription-Key", key()));
        List<Item> out = new ArrayList<>();
        for (var it : Json.objs(Json.obj(reply, "webPages"), "value")) out.add(new Item(Json.str(it, "name"), Json.str(it, "url"), Json.str(it, "snippet")));
        return out;
    }

    /** POST /tavily/search, the Tavily shape, keyed by Authorization: Bearer. */
    public List<Item> tavily(String q, int maxResults) {
        Object reply = post("/tavily/search", Map.of("query", q, "max_results", maxResults), bearer());
        List<Item> out = new ArrayList<>();
        for (var it : Json.objs(reply, "results")) out.add(new Item(Json.str(it, "title"), Json.str(it, "url"), Json.str(it, "content")));
        return out;
    }

    /** POST /exa/search, the Exa shape, keyed by x-api-key. */
    public List<Item> exa(String q, int numResults) {
        Object reply = post("/exa/search", Map.of("query", q, "numResults", numResults), Map.of("x-api-key", key()));
        List<Item> out = new ArrayList<>();
        for (var it : Json.objs(reply, "results")) out.add(new Item(Json.str(it, "title"), Json.str(it, "url"), Json.str(it, "text")));
        return out;
    }

    /** Every drop-in route, live, each with the address it replaces and a cURL line. No key, nothing charged. */
    public List<Dialect> dialects() {
        Object reply = get("/v1/search-dialects", Map.of(), Map.of());
        List<Dialect> out = new ArrayList<>();
        for (var d : Json.objs(Json.obj(reply, "data"), "dialects")) {
            out.add(new Dialect(Json.str(d, "id"), Json.str(d, "name"), Json.str(d, "kind"), Json.str(d, "replaces"), Json.str(d, "curl")));
        }
        return out;
    }

    /** The ready data lists whose title matches q, largest first. No key, nothing charged. */
    public List<ReadyList> findLists(String q, int limit) {
        Object reply = get("/v1/data/lists/search", Map.of("q", q, "limit", String.valueOf(limit)), Map.of());
        List<ReadyList> out = new ArrayList<>();
        for (var l : Json.objs(reply, "lists")) {
            out.add(new ReadyList(Json.str(l, "page"), Json.str(l, "title"), Json.str(l, "family"), (long) Json.num(l, "rows"), Json.num(l, "price_usd")));
        }
        return out;
    }

    private String key() {
        if (apiKey.isEmpty()) throw new NoKeyException();
        return apiKey;
    }

    private Map<String, String> bearer() {
        return Map.of("Authorization", "Bearer " + key());
    }

    private Object get(String path, Map<String, String> query, Map<String, String> headers) {
        StringBuilder target = new StringBuilder(baseUrl).append(path);
        String sep = "?";
        for (var e : new LinkedHashMap<>(query).entrySet()) {
            target.append(sep).append(enc(e.getKey())).append('=').append(enc(e.getValue()));
            sep = "&";
        }
        return send(HttpRequest.newBuilder(URI.create(target.toString())).GET(), headers);
    }

    private Object post(String path, Map<String, ?> body, Map<String, String> headers) {
        var builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body)));
        return send(builder, headers);
    }

    private Object send(HttpRequest.Builder builder, Map<String, String> headers) {
        builder.timeout(Duration.ofSeconds(90)).header("Accept", "application/json").header("User-Agent", USER_AGENT);
        headers.forEach(builder::header);
        HttpResponse<String> resp;
        try {
            resp = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        if (resp.statusCode() < 200 || resp.statusCode() > 299) throw new ApiException(resp.statusCode(), resp.body());
        return Json.parse(resp.body());
    }

    private static String enc(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }
}
