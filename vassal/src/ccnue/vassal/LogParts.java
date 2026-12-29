package ccnue.vassal;

import VASSAL.build.module.BasicLogger;
import VASSAL.command.Command;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps every part of a logged compound command across the log's rewrites, until core's LogSaver does it itself
 * (cc-ue-core PR 64, after v0.119.0; remove this class and its calls in AutoLog when CCN syncs to that release).
 *
 * <p>Vassal's {@code BasicLogger.LogCommand} takes a logged command's subcommands into log steps of their own and then
 * strips them from the original. Vassal writes a log once, at its end; this module rewrites it after every step, so from
 * the second write on a compound reached the file as its first command alone. In CCN that was a seat taken or swapped
 * during a logged game (the roster's Remove kept, its Add and the module's seat record lost). CCN's Back is not touched
 * by it: the steps taken back are taken out of the log (AutoLog.dropFromLog), not answered by a state line.
 */
final class LogParts {
  private LogParts() { }
  private static Map<Command, Command[]> parts = new IdentityHashMap<>();

  /** Before and after each write (event thread): note the parts of commands not seen before; put back every command's. */
  @SuppressWarnings("unchecked")
  static void keepWhole(BasicLogger bl) {
    try { Object o = ccue.vassal.VassalHooks.field("VASSAL.build.module.BasicLogger", "logOutput").get(bl); if (o instanceof List) keepWhole((List<Command>) o); }
    catch (Exception | LinkageError ignored) { /* the log is written as before */ }
  }
  static void keepWhole(List<Command> out) {
    Map<Command, Command[]> next = new IdentityHashMap<>();
    for (Command c : out) keep(c, next);
    parts = next;
    for (Command c : out) restore(c, next);
  }
  private static void keep(Command c, Map<Command, Command[]> next) {
    if (c == null || next.containsKey(c)) return;
    Command[] s = parts.get(c);
    if (s == null) s = c.getSubCommands();
    next.put(c, s);
    for (Command x : s) keep(x, next);
  }
  private static void restore(Command c, Map<Command, Command[]> kept) {
    Command[] s = kept.get(c);
    if (s == null) return;
    if (!java.util.Arrays.equals(c.getSubCommands(), s)) { c.stripSubCommands(); for (Command x : s) c.append(x); }
    for (Command x : s) restore(x, kept);
  }
}
