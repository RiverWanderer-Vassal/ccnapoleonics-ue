// SPDX-License-Identifier: LGPL-2.1-only. Test of AiNotebooks (core candidate): javac -cp "build/mod:$V/*" harness/AiNotebooksTest.java; prints ALL OK.
package ccnue.vassal;
import java.util.*;
public class AiNotebooksTest {
  static int fails = 0;
  static void eq(Object a, Object b, String w) { if (!Objects.equals(a, b)) { fails++; System.out.println("FAIL " + w + ": " + a + " != " + b); } }
  public static void main(String[] a) {
    eq(AiNotebooks.chain("rules", "gb-mcg4"), List.of("rules.gb-mcg4", "rules.gb-mcg", "rules.gb", "rules"), "chain gb");
    eq(AiNotebooks.chain("rules", "epic4"), List.of("rules.epic4", "rules.epic", "rules"), "chain epic");
    eq(AiNotebooks.chain("rules", null), List.of("rules"), "chain none");
    eq(AiNotebooks.chain("rules", "solo-cdg"), List.of("rules.solo-cdg", "rules.solo", "rules"), "chain solo");
    String json = "{ \"cca\": { \"rules\": \"https://x/cca\" },\n \"ccn\": { \"rules\": \"https://x/ccn\", \"rules.epic\": \"https://x/epic\", \"module\": \"https://x/mod\" } }";
    Map<String,String> m = AiNotebooks.parse(json, "ccn");
    eq(m.get("rules.epic"), "https://x/epic", "parse"); eq(m.size(), 3, "parse size");
    eq(AiNotebooks.parse(json, "ccm").size(), 0, "parse missing");
    AiNotebooks n = new AiNotebooks("zz-test", Map.of("rules", "https://b/rules"));
    eq(n.url("rules", "epic4"), "https://b/rules", "built-in fallback");
    eq(n.url("module", null), null, "no module");
    n.online = AiNotebooks.parse(json, "ccn");
    eq(n.url("rules", "epic4"), "https://x/epic", "online epic");
    eq(n.url("rules", "gb8"), "https://x/ccn", "online gb falls back");
    eq(n.url("module", "epic4"), "https://x/mod", "module");
    n.online = Map.of("rules", "javascript:alert(1)");
    eq(n.url("rules", null), "https://b/rules", "non-https refused");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
  }
}
