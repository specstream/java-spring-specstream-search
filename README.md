# Java client for live web search, page extraction and the Google CSE, Bing, Tavily and Exa APIs

A Java 21 client on `java.net.http.HttpClient` with no dependency, for [SpecStream](https://specstream.ai/search-api?src=gh-java), the live web data engine. One key answers SpecStream's own Search and Extract APIs and the drop-in routes that speak Google Custom Search, Bing Web Search v7, Tavily and Exa in their own request and reply shapes. Drop it into a Spring Boot service as one bean.

| Method | Route on `https://api.specstream.ai` | Key goes | Reply you read |
|---|---|---|---|
| `webSearch` | `GET /v1/web-search` | `Authorization: Bearer` | `data.sources[]` |
| `extract` | `POST /v1/extract` | `Authorization: Bearer` | `data.results[]`, page text as Markdown |
| `googleCse` | `GET /customsearch/v1` | `key=` in the address | `items[]` |
| `bing` | `GET /v7.0/search` | `Ocp-Apim-Subscription-Key` | `webPages.value[]` |
| `tavily` | `POST /tavily/search` | `Authorization: Bearer` | `results[]` |
| `exa` | `POST /exa/search` | `x-api-key` | `results[]` |

Every search runs on the fast tier: $1 per 1,000 searches, 937 ms median over 6,548 live calls in the 7 days to December 1, 2026. Google ends the Custom Search JSON API on January 1, 2027, and Microsoft retired the Bing Search APIs in August 2025; both requests answer here unchanged. SpecStream is first on WideSearch and scores 99 on SimpleQA Verified.

## Run

```bash
git clone https://github.com/specstream/java-spring-specstream-search
cd java-spring-specstream-search
javac -d out $(find src/main -name '*.java')
java -cp out ai.specstream.Main check        # live, no key, nothing charged
```

```
API reachable: 70 drop-in APIs on 78 routes at https://api.specstream.ai
  Google Custom Search JSON API    replaces https://www.googleapis.com
  Tavily                           replaces https://api.tavily.com
  Exa                              replaces https://api.exa.ai
  Bing Web Search API v7           replaces https://api.bing.microsoft.com/v7.0/search
  ready list:    204755 rows  /data/nonprofits/california
```

Or with Maven: `mvn -q package && java -jar target/specstream-search-1.0.0.jar check`.

Get a key under Agents & API at [specstream.ai/workspace](https://specstream.ai/workspace). A new account gets $2 of credit with no card, which is 2,000 fast searches.

```bash
export SPECSTREAM_API_KEY=your_key
java -cp out ai.specstream.Main search "Spring Boot 3.4 release notes"
java -cp out ai.specstream.Main extract https://openjdk.org/projects/jdk/21/
java -cp out ai.specstream.Main cse "best crm for startups"
java -cp out ai.specstream.Main bing "best crm for startups"
java -cp out ai.specstream.Main tavily "best crm for startups"
java -cp out ai.specstream.Main exa "best crm for startups"
```

## In your code

Copy the two files in `src/main/java/ai/specstream` (`SpecStream.java`, `Json.java`) or install the jar with `mvn install`.

```java
SpecStream ss = SpecStream.fromEnv(); // reads SPECSTREAM_API_KEY

for (var s : ss.webSearch("latest PostgreSQL release notes", 10)) {
    System.out.println(s.title() + " " + s.url());
}

var pages = ss.extract(List.of("https://www.postgresql.org/docs/release/"));
System.out.println(pages.get(0).text()); // Markdown, also from PDFs and Office files
```

In Spring Boot, one shared client is enough, as `HttpClient` is thread safe:

```java
@Configuration
class SpecStreamConfig {
    @Bean
    SpecStream specStream(@Value("${specstream.api-key}") String key) {
        return new SpecStream(key);
    }
}

@RestController
class SearchController {
    private final SpecStream specStream;

    SearchController(SpecStream specStream) {
        this.specStream = specStream;
    }

    @GetMapping("/search")
    List<SpecStream.Source> search(@RequestParam String q) {
        return specStream.webSearch(q, 10);
    }
}
```

Every field of a reply is read null safe: a missing or null value comes back as an empty string or zero, never a `NullPointerException`. A reply outside 2xx throws `SpecStream.ApiException` with the status and the body in that route's own error shape, so a Bing caller still reads `InvalidAuthorization` and a Tavily caller still reads `detail.error`.

## Moving code you already have

Keep your client and change the base address:

```diff
- https://www.googleapis.com/customsearch/v1?key=GOOGLE_KEY&cx=CX&q=...
+ https://api.specstream.ai/customsearch/v1?key=SPECSTREAM_KEY&q=...
- https://api.bing.microsoft.com/v7.0/search
+ https://api.specstream.ai/v7.0/search
- https://api.tavily.com/search
+ https://api.specstream.ai/tavily/search
- https://api.exa.ai/search
+ https://api.specstream.ai/exa/search
```

`ss.dialects()` lists all 70 APIs SpecStream answers, live, each with the address it replaces and a cURL line. SerpApi, Serper, Brave, Firecrawl and Jina Reader are among them.

## Prices

| | Price |
|---|---|
| Free credit on sign-up | $2, which is 2,000 fast searches, no card |
| Fast search, every drop-in route | $1 per 1,000 |
| Extract API, page text as Markdown | $0.80 per 1,000 pages |
| [Monthly Pro Pass](https://specstream.ai/v1/billing/credit-plans/checkout?plan=starter) | $49 a month: 5,000 ready list rows a month and $49 of API credit |

## Links

* Search API: [specstream.ai/search-api](https://specstream.ai/search-api)
* Extract API: [specstream.ai/extract-api](https://specstream.ai/extract-api)
* Moving from Google Custom Search: [specstream.ai/migrate/google-cse](https://specstream.ai/migrate/google-cse)
* Moving from Bing Web Search v7: [specstream.ai/migrate/bing-web-search-v7](https://specstream.ai/migrate/bing-web-search-v7)
* Every drop-in API: [specstream.ai/migrate](https://specstream.ai/migrate)
* Prices: [specstream.ai/pricing](https://specstream.ai/pricing)

## Related data and plans

* Side by side: [SerpApi alternative](https://specstream.ai/alternatives/serpapi), [Exa alternative](https://specstream.ai/alternatives/exa), [Tavily alternative](https://specstream.ai/alternatives/tavily), [Firecrawl alternative](https://specstream.ai/alternatives/firecrawl)
* Open samples with DOIs: [SpecStream tools](https://zenodo.org/records/23904369) and [Open Web Authority 100K](https://zenodo.org/records/24798026)
* API reference, quickstarts and the MCP server: [specstream.ai/docs](https://specstream.ai/docs)
* Every request ready to run in Postman: [SpecStream API collection](https://www.postman.com/specstream-9463290/specstream/collection/b1o0cmn/specstream-api)
* Ready datasets searched in plain words: [dataset finder](https://specstream.ai/tools/dataset-finder)
* Current offers: [specstream.ai/deals](https://specstream.ai/deals)
* Monthly plans: Starter $49, Growth $199 and Scale $499, each fee paid back as API credit; Enterprise from $2,500 a month. Every new account starts with $2 of credit, no card: [specstream.ai/pricing](https://specstream.ai/pricing)

## License

MIT
