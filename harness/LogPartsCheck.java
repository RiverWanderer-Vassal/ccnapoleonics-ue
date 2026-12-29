package ccnue.vassal;
// Check: LogParts keeps a logged seat change whole across three log writes (no Vassal running). Compile with -cp "build/mod:$V/*"; prints ALL OK.
import VASSAL.build.module.BasicLogger;
import VASSAL.command.*;
import java.util.*;
public class LogPartsCheck {
  static final class N extends Command { final String n; N(String n){this.n=n;} protected void executeCommand(){} protected Command myUndoCommand(){return null;} }
  static void names(Command c, List<String> o){ Command i = c instanceof BasicLogger.LogCommand ? ((BasicLogger.LogCommand)c).getLoggedCommand() : c; if (i instanceof N) o.add(((N)i).n); for (Command x: c.getSubCommands()) names(x,o); }
  public static void main(String[] a){
    Command seat = new N("PYREMOVE").append(new N("PLAYER")).append(new N("CCN6P"));
    List<Command> out = new ArrayList<>(List.of(new N("CCN6A 1"), seat));
    boolean ok = true;
    for (int w=1; w<=3; w++){ LogParts.keepWhole(out); List<String> g=new ArrayList<>(); for (Command c: out) names(new BasicLogger.LogCommand(c,null,null), g); LogParts.keepWhole(out); System.out.println("write "+w+": "+g); ok &= g.size()==4; }
    System.out.println(ok ? "ALL OK" : "FAILED");
  }
}
