package ai.specstream;

import java.util.List;
import java.util.Map;

/** Plain checks with no test framework: java -cp out ai.specstream.JsonTest */
public final class JsonTest {
    public static void main(String[] args) {
        Object v = Json.parse("{\"a\":null,\"b\":[1,2.5,\"x\\u00e9\\n\"],\"c\":{\"d\":true},\"big\":2960824321,\"huge\":123456789012345678901234}");
        check(Json.str(v, "a").isEmpty(), "null reads as empty text");
        check(Json.str(v, "missing").isEmpty(), "missing reads as empty text");
        check(Json.objs(v, "a").isEmpty(), "null array reads as empty list");
        check(((List<?>) ((Map<?, ?>) v).get("b")).get(2).equals("xé\n"), "escapes");
        check(Json.num(v, "big") == 2960824321d, "long number");
        check(Json.num(v, "huge") > 1e23, "number past long reads as double");
        check(Boolean.TRUE.equals(Json.obj(v, "c").get("d")), "nested object");
        check(Json.write(Map.of("q", "a \"b\"")).equals("{\"q\":\"a \\\"b\\\"\"}"), "writer quotes");
        System.out.println("JsonTest: 8 checks passed");
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
