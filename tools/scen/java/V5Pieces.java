// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import VASSAL.tools.SequenceEncoder;
import java.nio.file.*; import java.util.*;
/** Dump the pieces of a decoded v5 save as JSON lines: map, x, y, and each trait's (type, state), outermost first. */
public class V5Pieces {
  public static void main(String[] a) throws Exception {
    String s = new String(Files.readAllBytes(Paths.get(a[0])), "UTF-8");
    StringBuilder out = new StringBuilder();
    for (String c : s.split("\u001b")) {
      if (!c.startsWith("+/")) continue;
      SequenceEncoder.Decoder d = new SequenceEncoder.Decoder(c, '/');
      d.nextToken(); String id = d.nextToken(); String type = d.nextToken(); String state = d.nextToken();
      List<String[]> traits = new ArrayList<>();
      while (type != null) {
        SequenceEncoder.Decoder td = new SequenceEncoder.Decoder(type, '\t'), sd = new SequenceEncoder.Decoder(state == null ? "" : state, '\t');
        String t = td.nextToken(""), st = sd.nextToken("");
        traits.add(new String[] { t, st });
        if (t.startsWith("piece;")) break;
        type = td.hasMoreTokens() ? td.nextToken() : null; state = sd.hasMoreTokens() ? sd.nextToken() : null;
      }
      out.append("{\"id\":").append(q(id)).append(",\"traits\":[");
      for (int i = 0; i < traits.size(); i++) out.append(i > 0 ? "," : "").append("[").append(q(traits.get(i)[0])).append(",").append(q(traits.get(i)[1])).append("]");
      out.append("]}\n");
    }
    Files.write(Paths.get(a[1]), out.toString().getBytes("UTF-8"));
  }
  static String q(String x) {
    StringBuilder b = new StringBuilder("\"");
    for (char c : x.toCharArray()) { if (c == '"' || c == '\\') b.append('\\').append(c); else if (c < 32) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
    return b.append('"').toString();
  }
}
