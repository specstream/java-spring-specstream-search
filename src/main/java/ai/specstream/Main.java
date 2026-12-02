package ai.specstream;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Command line:
 * <pre>
 * check                 live, no key, nothing charged
 * search QUERY          GET  /v1/web-search
 * extract URL...        POST /v1/extract
 * cse | bing | tavily | exa QUERY
 * </pre>
 */
public final class Main {
    public static void main(String[] args) {
        if (args.length == 0) {
            System.err.println("usage: check | search <q> | extract <url>... | cse <q> | bing <q> | tavily <q> | exa <q>");
            System.exit(2);
        }
        SpecStream ss = SpecStream.fromEnv();
        String rest = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        try {
            switch (args[0]) {
                case "check" -> check(ss);
                case "search" -> print(ss.webSearch(rest, 10).stream().map(s -> new SpecStream.Item(s.title(), s.url(), s.snippet())).toList());
                case "extract" -> ss.extract(List.of(Arrays.copyOfRange(args, 1, args.length))).forEach(p -> {
                    String text = p.text().length() > 1500 ? p.text().substring(0, 1500) + "..." : p.text();
                    System.out.printf("# %s (%s, %s)%n%s%n%n", p.title(), p.url(), p.status(), text);
                });
                case "cse" -> print(ss.googleCse(rest, 10));
                case "bing" -> print(ss.bing(rest, 10));
                case "tavily" -> print(ss.tavily(rest, 5));
                case "exa" -> print(ss.exa(rest, 10));
                default -> {
                    System.err.println("unknown command: " + args[0]);
                    System.exit(2);
                }
            }
        } catch (SpecStream.ApiException | SpecStream.NoKeyException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    private static void print(List<SpecStream.Item> items) {
        for (int i = 0; i < items.size(); i++) System.out.printf("%d. %s%n   %s%n", i + 1, items.get(i).title(), items.get(i).link());
    }

    /** Live calls that need no key and cost nothing, then whether a key is set. */
    private static void check(SpecStream ss) {
        var dialects = ss.dialects();
        Set<String> names = new HashSet<>();
        dialects.forEach(d -> names.add(d.name()));
        System.out.printf("API reachable: %d drop-in APIs on %d routes at %s%n", names.size(), dialects.size(), ss.baseUrl());
        for (var d : dialects) {
            if (Set.of("google", "bing", "tavily", "exa").contains(d.id())) System.out.printf("  %-32s replaces %s%n", d.name(), d.replaces());
        }
        for (var l : ss.findLists("nonprofits", 3)) System.out.printf("  ready list: %9d rows  %s%n", l.rows(), l.page());
        if (!ss.hasKey()) {
            System.out.println("SPECSTREAM_API_KEY is not set: search, extract and the drop-in routes need it (Agents & API at https://specstream.ai/workspace)");
        }
    }
}
