// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccue.vassal.RosterScrub;
import VASSAL.tools.SequenceEncoder;
import java.io.File;
import java.util.*;

/**
 * Checks core's RosterScrub on CCN files (19 Nov 2026; built here, released in cc-ue-core v0.13.0). With no argument: synthetic encoded games (nested commands and log entries, as
 * VASSAL's GameModule.encode and BasicLogger write them). With a .vlog or .vsav: scrubs a copy and checks that every
 * roster password is gone and that the text is otherwise the original with each password replaced. Prints ALL OK.
 * Never prints a password.
 *   javac -cp "build/mod:$V/*" -d out harness/RosterScrubCheck.java; java -cp "out:build/mod:$V/*" RosterScrubCheck [file]
 */
public class RosterScrubCheck {
  static int bad;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) bad++; }
  static final char ESC = 27;
  static String comp(String first, String... subs) { SequenceEncoder se = new SequenceEncoder(first, ESC); for (String s : subs) se.append(s); return se.getValue(); }
  static String add(String id, String name, String side) { return "PLAYER\t" + new SequenceEncoder('\t').append(id).append(name).append(side).getValue(); }

  public static void main(String[] a) throws Exception {
    if (a.length == 0) synthetic(); else real(new File(a[0]));
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }

  static void synthetic() {
    String p1 = "Secret\\One;x", p2 = "pw two", p3 = "allies";
    String start = comp("begin_save", add(p1, "Mark B", "French"), add(p2, "Nick", "Allies"), "CCN6S\tstate\\with\ttabs", "end_save");
    String log1 = "LOG\t" + comp("CCN6A\t12\tmove", comp("", "PYREMOVE\t" + p2, add(p2, "Nick", "<observer>")));
    String log2 = "LOG\t" + comp(add(p3, "Guest", "Allies"));
    String game = comp(start, log1, log2, "CCN6P\tFrench\tMark B");
    check(RosterScrub.scrub("CCN6A\t1\tx").equals("CCN6A\t1\tx"), "no roster: unchanged");
    String plain = comp("begin_save", "a\tb", "LOG\t" + comp("x", "y\\z"), "end_save");
    check(RosterScrub.scrub(plain).equals(plain), "nested, no roster: identical text");
    String s = RosterScrub.scrub(game);
    check(!s.contains("Secret") && !s.contains("pw two"), "passwords gone");
    check(s.contains(add("french", "Mark B", "French")), "French seat -> french");
    check(s.contains(add("allies2", "Nick", "Allies")) || s.contains(add("allies", "Nick", "Allies")), "Allies seat -> allies(n)");
    check(s.contains("CCN6S\tstate\\with\ttabs") || s.contains("CCN6S\\tstate"), "other commands kept");
    // the same password gets the same replacement everywhere (the remove, the re-add as observer)
    String nick = s.contains(add("allies", "Nick", "Allies")) ? "allies" : "allies2";
    check(s.contains("PYREMOVE\t" + nick) && s.contains(add(nick, "Nick", "<observer>")), "one replacement per password (" + nick + ")");
    check(RosterScrub.scrub(s).equals(s), "scrubbing twice changes nothing more");
    // a password that is already a side name stays distinct from the other Allies player
    check(!nick.equals("allies") || !s.contains(add("allies", "Guest", "Allies")), "two Allies players stay apart");
    // observers
    String obs = RosterScrub.scrub(comp("begin_save", add("o1", "A", "<observer>"), add("o2", "B", "")));
    check(obs.contains(add("observer", "A", "<observer>")) && obs.contains(add("observer2", "B", "")), "observers -> observer, observer2");
    String multi = RosterScrub.scrub(comp("begin_save", add("q", "A", "French 1"), add("r", "B", "Allies  2")));
    check(multi.contains(add("french1", "A", "French 1")) && multi.contains(add("allies2", "B", "Allies  2")), "seats with spaces -> french1, allies2");
  }

  static void real(File f) throws Exception {
    File copy = File.createTempFile("scrubcheck", f.getName().substring(f.getName().lastIndexOf('.')));
    java.nio.file.Files.copy(f.toPath(), copy.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    Map<String, String> before = passwords(copy);
    System.out.println("roster passwords found: " + before.size() + ", sides " + before.values());
    check(!before.isEmpty(), "the file has roster passwords");
    String t0 = text(copy);
    boolean changed = RosterScrub.scrubFile(copy);
    check(changed, "file rewritten");
    Map<String, String> after = passwords(copy);
    for (String id : before.keySet()) check(!after.containsKey(id), "a password is gone (side " + before.get(id) + ")");
    String t1 = text(copy), expect = t0;
    Map<String, String> to = repl(before);
    for (Map.Entry<String, String> e : to.entrySet()) {   // simple passwords appear unescaped: the text is the original with each replaced
      expect = expect.replace("PLAYER\t" + e.getKey() + "\t", "PLAYER\t" + e.getValue() + "\t").replace("PYREMOVE\t" + e.getKey(), "PYREMOVE\t" + e.getValue());
    }
    check(t1.equals(expect), "otherwise the same text (" + t0.length() + " -> " + t1.length() + " chars)");
    System.out.println("scrubbed copy: " + copy);
  }
  static Map<String, String> passwords(File f) throws Exception { return RosterScrub.passwords(f); }
  static Map<String, String> repl(Map<String, String> ids) { return RosterScrub.replacements(ids); }
  static String text(File f) throws Exception {
    try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.FileInputStream(f))) {
      for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) if (e.getName().equals("savedGame")) { java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); new VASSAL.tools.io.DeobfuscatingInputStream(z).transferTo(b); return b.toString("UTF-8"); }
    }
    return null;
  }
}
