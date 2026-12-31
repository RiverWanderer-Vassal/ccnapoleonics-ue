package ccnue.ui;
import java.util.*;
import ccnue.engine.*;
import ccnue.engine.Board.Hex;
/** Core TerrainByRule in the hover's terrain band (Mark, 31 Dec 2026): a terrain the special rule names heads the band with
 *  "Plays as <tile>"; an effect the rule changes is marked "In this battle"; plain ground and plain swaps as they were; the
 *  12 Days build unchanged. */
public final class TerrainRuleHoverCheck {
  static int bad = 0, n = 0;
  static void check(boolean ok, String what) { n++; if (!ok) { bad++; System.out.println("FAIL " + what); } }
  static Game game(String code) { for (String t : Scenario.builtIn()) { Scenario sc = Scenario.parse(t); if (sc.code.equals(code)) { Game g = new Game(sc, new Random(1)); g.start(Collections.emptySet()); return g; } } throw new IllegalStateException(code); }
  static String band(Game g, String hex) { String s = MiniAid.terrain(g, Board.parse(hex)); int a = s.indexOf("<b>"), b = s.indexOf("</td>"); return s.substring(a, b).replaceAll("<[^>]+>", "|").replaceAll("\\|+", "|"); }
  public static void main(String[] a) {
    String[][] cases = {
      { "B006", "12,1", "|Fortress of Almeida|Plays as Town|" },
      { "BH05", "3,4", "|Farm|Plays as Walled Garden|" },
      { "M513", "10,2", "|Chateau|Plays as Walled Farm|" },
      { "S108", "1,9", "|Abbey of Santa Fe|Plays as Town|" },
      { "B011", "5,4", "|Fordable River|In this battle|" },
      { "A303", null, "FORD" },
      { "B001", null, "plain" },
    };
    for (String[] c : cases) {
      Game g = game(c[0]); String hex = c[1];
      if (hex == null) for (Hex h : g.board.allHexes()) { Board.Terrain t = g.board.tile(h); if (c[2].equals("FORD") ? t == Board.Terrain.FORD : t == Board.Terrain.FORDABLE_RIVER || t == Board.Terrain.HILL) { hex = h.toString(); break; } }
      String got = band(g, hex);
      if (c[2].equals("FORD")) check(got.contains("In this battle"), c[0] + " ford: " + got);
      else if (c[2].equals("plain")) check(!got.contains("In this battle") && !got.contains("Plays as"), c[0] + " plain: " + got);
      else check(got.equals(c[2]), c[0] + " " + hex + ": " + got + " (want " + c[2] + ")");
      System.out.println(c[0] + " " + hex + " " + got);
    }
    Game.alphaRules = true;
    check(!band(game("B006"), "12,1").contains("Plays as") && !band(game("B011"), "5,4").contains("In this battle"), "12 Days: as it was");
    System.out.println(bad == 0 ? "ALL OK (" + n + " checks)" : bad + " FAILED");
    System.exit(0);
  }
}
