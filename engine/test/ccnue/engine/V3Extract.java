// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
// Bot thread analysis tool (15 Nov 2026); see docs/ai-tactics.md, "Battle plans per scenario".

import java.nio.file.*; import java.util.*; import java.util.regex.*; import ccue.vlog.*;
/** v3 log extract (bot thread): card plays and turns from the chat, units taken off the map by edge (banner tracks). */
public class V3Extract { public static void main(String[] a) throws Exception {
  OffsetGrid G = new OffsetGrid(75, 118.5, 87, 133, 75.33);
  Pattern PLAY = Pattern.compile("\\* .*?(French|Allies|British|Austrian|Prussian|Russian|Spanish|Portuguese) plays (.+)$"), END = Pattern.compile("\\) (\\w+) - Ends Turn"), ROLL = Pattern.compile("rolls (\\d+) di");
  for (String fn : a) {
    List<String> fl = SavedGame.flat(SavedGame.text(Files.readAllBytes(Paths.get(fn))));
    Map<String,String> names = new HashMap<>(); List<String> setup = new ArrayList<>(); for (String e : fl) if (!e.startsWith("LOG")) setup.add(e);
    Map<String,Boolean> onb = new HashMap<>();
    for (LegacyPiece p : LegacyPiece.all(setup)) if (p.name != null && p.name.matches("(?i).*(infantry|cavalry|artillery|guard|militia|cossack|grenadier|leader).*") && "Main Map".equals(p.map)) { int[] h = G.hex(p.x,p.y); boolean on = h[0]>=1&&h[1]>=1&&h[1]<=9&&h[0]<=13; names.put(p.id, p.name); onb.put(p.id, on); }
    StringBuilder out = new StringBuilder(); int turn = 0; int bTop = 0, bBottom = 0; int rolls = 0;
    for (String e : fl) {
      if (!e.startsWith("LOG")) continue; String b = e.substring(4);
      if (b.startsWith("CHAT")) {
        String t = b.substring(4).replaceAll("<[^>]*>", "").replace("&lt;","<").replace("&gt;",">").replace("&amp;","&");
        Matcher m = PLAY.matcher(t); if (m.find()) { out.append("  ").append(m.group(1)).append(" plays ").append(m.group(2).replace(" *","").trim()).append("\n"); continue; }
        m = END.matcher(t); if (m.find()) { turn++; out.append("*** ").append(m.group(1)).append(" ends turn ").append(turn).append(" (dice rolled: ").append(rolls).append(") ***\n"); rolls = 0; continue; }
        m = ROLL.matcher(t); if (m.find()) rolls += Integer.parseInt(m.group(1));
      } else if (b.startsWith("M/")) {
        String[] f = b.split("/", -1); if (f.length < 5 || !names.containsKey(f[1])) continue;
        int x, y; try { x = Integer.parseInt(f[3]); y = Integer.parseInt(f[4]); } catch (Exception ex) { continue; }
        boolean was = onb.get(f[1]); int[] h = G.hex(x,y); boolean on = "Main Map".equals(f[2]) && h[0]>=1&&h[1]>=1&&h[1]<=9&&h[0]<=13; onb.put(f[1], on);
        if (was && !on && "Main Map".equals(f[2])) {
          if (y > 760) { bBottom++; out.append("  eliminated (top side): ").append(names.get(f[1])).append(" -> banner ").append(bTop).append("-").append(bBottom).append("\n"); }
          else if (y < 80) { bTop++; out.append("  eliminated (bottom side): ").append(names.get(f[1])).append(" -> banner ").append(bTop).append("-").append(bBottom).append("\n"); }
        }
      }
    }
    System.out.println("### " + Paths.get(fn).getFileName() + " (v3)  final banners from eliminations: TOP " + bTop + ", BOTTOM " + bBottom + "  (objective and temporary banners not counted)");
    System.out.print(out);
  } } }
