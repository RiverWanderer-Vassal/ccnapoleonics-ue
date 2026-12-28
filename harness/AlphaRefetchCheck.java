import ccue.vassal.*;
import com.sun.net.httpserver.*; import java.io.*; import java.net.*; import java.nio.file.*; import java.util.*;
/** A held 12 Days battle file is fetched again once a run and replaced when the service's copy changed (28 Dec 2026),
 *  against a mock service: javac -cp build/mod:VASSAL/lib/* ; java -Djava.awt.headless=true AlphaRefetchCheck */
public class AlphaRefetchCheck {
  static volatile byte[] bh04 = "old".getBytes(); static volatile int fileStatus = 200; static int fetches = 0;
  static void check(boolean ok, String what) { System.out.println((ok ? "OK   " : "FAIL ") + what); if (!ok) System.exit(1); }
  public static void main(String[] a) throws Exception {
    HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    String key = "0".repeat(64);
    s.createContext("/alpha/status", x -> { byte[] b = ("{\"name\":\"t\",\"today\":5,\"steps\":[{\"id\":\"d5\",\"opens\":\"2026-12-28\",\"open\":true,\"done\":false,\"kind\":\"battles\",\"lessons\":[],\"scenarios\":[\"BH04\"],\"played\":[],\"need\":1,\"have\":0}],\"keys\":{\"d5\":\"" + key + "\"}}").getBytes(); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    s.createContext("/alpha/file", x -> { String q = new String(x.getRequestBody().readAllBytes()); fetches++;
      byte[] b = q.contains("notes") ? "notes".getBytes() : bh04; int st = q.contains("notes") ? 200 : fileStatus;
      if (st != 200) b = "{\"error\":\"down\"}".getBytes(); x.sendResponseHeaders(st, b.length); x.getResponseBody().write(b); x.close(); });
    s.start(); String url = "http://127.0.0.1:" + s.getAddress().getPort();
    File dir = Files.createTempDirectory("alpha").toFile(); File f = new File(dir, "BH04.txt.enc");
    AlphaContent c = new AlphaContent(k -> null, (k, v) -> { });
    AlphaDays run1 = new AlphaDays("CCNue", dir, c);
    run1.sync(url, "x"); check(Arrays.equals(Files.readAllBytes(f.toPath()), "old".getBytes()) && run1.downloaded() == 2, "first sync downloads both files");
    run1.sync(url, "x"); check(run1.downloaded() == 0, "same run: held files not fetched again");
    int before = fetches; bh04 = "new".getBytes(); run1.sync(url, "x"); check(fetches == before && Arrays.equals(Files.readAllBytes(f.toPath()), "old".getBytes()), "same run: no fetch, the held copy stays");
    AlphaDays run2 = new AlphaDays("CCNue", dir, c);
    run2.sync(url, "x"); check(Arrays.equals(Files.readAllBytes(f.toPath()), "new".getBytes()) && run2.downloaded() == 1, "next run: the changed battle replaced, the unchanged notes kept (1 file)");
    AlphaDays run3 = new AlphaDays("CCNue", dir, c);
    run3.sync(url, "x"); check(run3.downloaded() == 0, "next run, nothing changed: nothing replaced");
    fileStatus = 500; AlphaDays run4 = new AlphaDays("CCNue", dir, c);
    run4.sync(url, "x"); check(run4.failed() == null && Arrays.equals(Files.readAllBytes(f.toPath()), "new".getBytes()), "service fails on a held file: copy kept, no failure reported");
    fileStatus = 200; bh04 = "newer".getBytes(); run4.sync(url, "x"); check(Arrays.equals(Files.readAllBytes(f.toPath()), "newer".getBytes()), "a held file that failed is tried again later in the run");
    s.stop(0); System.out.println("all passed");
  } }
