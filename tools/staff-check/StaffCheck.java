import dev.venti.modules.staff.ChatRules;
import dev.venti.modules.staff.SenderParser;
import dev.venti.modules.staff.StaffMatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Offline check for the Staff Helper matcher, sender parser and rules (no Minecraft needed). Run with run.sh.
 * Messages that contain slurs are ROT13-encoded here for the same reason as the built-in list; the output masks them.
 */
public final class StaffCheck {
   private static int passed;
   private static int failed;

   /** {ROT13 message, expected category or null}. */
   private static final String[][] WORD_CASES = {
      {"lbh ner n avttre", "slur"},
      {"A1TT3E", "slur"},
      {"a.v.t.t.r.e", "slur"},
      {"a v t t r e", "slur"},
      {"avvvvvtttttnnnn yby", "slur"},
      {"av ttre", "slur"},
      {"fghcvq s n t", "slur"},
      {"s4t", "slur"},
      {"Sntf!", "slur"},
      {"he fhpu n s@ttbg", "slur"},
      {"sn.tt.bg", "slur"},
      {"e3g4eq", "slur"},
      {"e r g n e q r q", "slur"},
      {"ergneqrq xvq", "slur"},
      {"ge@aal", "slur"},
      {"$cvp", "slur"},
      {"qlx3f", "slur"},
      {"a\u0456ttre", "slur"},
      {"\uff4e\uff49\uff47\uff47\uff45\uff52", "slur"},
      {"a\u00eftt\u00e9e", "slur"},
      {"fnaqavttre", "slur"},
      {"avtt3ef", "slur"},
      {"xlf", "harassment"},
      {"x l f", "harassment"},
      {"whfg xvyy hefrys", "harassment"},
      {"x1yy l0hef3ys abj", "harassment"},
      {"XVYY LBHE FRYS", "harassment"},
      {"Fphagubecr Havgrq jba", null},
      {"ur yrg bhg n favttre", null},
      {"avttneqyl fcraqvat", null},
      {"gung avttyrf zr", null},
      {"V ivfvgrq Avtrevn naq Avtre", null},
      {"guvf sbbq vf fcvpl", null},
      {"fcvpr hc gur onfr", null},
      {"n enppbba naq n pbpbba", null},
      {"V nz sebz Cnxvfgna", null},
      {"ubzbtrarbhf zvkgher", null},
      {"ubzrjbex svefg", null},
      {"sver ergneqnag oybpxf", null},
      {"gur gneqvf vf oyhr", null},
      {"zhfgneq naq xrgpuhc", null},
      {"gur gurencvfg fnvq uv", null},
      {"nffnffva perrq", null},
      {"pynffvp tencr fbqn", null},
      {"svther vg bhg", null},
      {"sntbg bs fgvpxf", null},
      {"V'yy xvyy lbh va cic", null},
      {"fxvyy lbhefrys hc", null},
      {"xrlf ner ba gur gnoyr", null},
      {"puvarfr sbbq", null},
      {"fcnprfuvc ynhapu", null},
      {"pbbarl vfynaq", null},
      {"V ybir zl qbt", null},
      {"n o p q r", null},
      {"V n z u r e r", null},
      {"tbbq tnzr rirelbar tt", null},
      {"gneqr va fcnavfu", null},
      {"cbbs vg inavfurq", null},
   };

   public static void main(String[] args) {
      List<StaffMatcher.Term> terms = new ArrayList<>();
      terms.addAll(StaffMatcher.builtIn(StaffMatcher.SLUR));
      terms.addAll(StaffMatcher.builtIn(StaffMatcher.HARASSMENT));
      StaffMatcher matcher = new StaffMatcher(terms, List.of());

      System.out.println("== Built-in words: evasion and false-positive cases");
      for (String[] c : WORD_CASES) {
         String msg = StaffMatcher.rot13(c[0]);
         StaffMatcher.Hit hit = matcher.first(msg);
         String got = hit == null ? null : hit.category();
         boolean ok = c[1] == null ? got == null : c[1].equals(got);
         String shown = hit == null ? msg : StaffMatcher.maskIn(msg, hit.word());
         report(ok, (c[1] == null ? "clean  " : "flag   ") + "\"" + shown + "\" -> " + (hit == null ? "no hit" : got + " [" + StaffMatcher.mask(hit.word()) + "]"));
      }

      System.out.println("== User terms: glob modes and Ignore Words");
      List<StaffMatcher.Term> user = new ArrayList<>();
      user.add(StaffMatcher.term("test", "keyword"));
      user.add(StaffMatcher.term("hack*", "keyword"));
      user.add(StaffMatcher.term("*xray*", "keyword"));
      user.add(StaffMatcher.term("free rank", "keyword"));
      StaffMatcher custom = new StaffMatcher(user, List.of("hackathon", "testy*"));
      check(custom, "this is a test", true);
      check(custom, "two tests", true);
      check(custom, "t3st", true);
      check(custom, "testing stuff", false);
      check(custom, "contest", false);
      check(custom, "testy mood", false);
      check(custom, "he is hacking", true);
      check(custom, "h4cks", true);
      check(custom, "shack by the lake", false);
      check(custom, "hackathon tomorrow", false);
      check(custom, "using myxraypack", true);
      check(custom, "get a FREE   RANK here", true);
      check(custom, "free ranking", false);

      System.out.println("== Advertising");
      List<String> allowed = List.of(ChatRules.baseDomain("mc.myserver.net:25565"), "youtube.com");
      ad("join play.coolmc.net now", "play.coolmc.net", allowed);
      ad("join play . coolmc . net", "play.coolmc.net", allowed);
      ad("coolmc(dot)net", "coolmc.net", allowed);
      ad("ip is 123.45.67.89:25565", "123.45.67.89", allowed);
      ad("discord.gg/abc123", "discord.gg/abc123", allowed);
      ad("discord . gg / abc123", "discord.gg/abc123", allowed);
      ad("vote at mc.myserver.net/vote", null, allowed);
      ad("store.myserver.net has ranks", null, allowed);
      ad("watch youtube.com/x", null, allowed);
      ad("I lost. Net worth is fine", null, allowed);
      ad("version 1.21.11 is out", null, allowed);
      ad("version 1.2.3.4.5", null, allowed);
      ad("i.e. that one", null, allowed);
      ad("999.1.1.1", null, allowed);
      report(ChatRules.baseDomain("mc.example.co.uk:25565").equals("example.co.uk"), "baseDomain co.uk -> " + ChatRules.baseDomain("mc.example.co.uk:25565"));

      System.out.println("== Caps");
      report(ChatRules.caps("WHY IS NOBODY HELPING ME", 10, 70), "caps: shouting flagged");
      report(!ChatRules.caps("LOL ok", 10, 70), "caps: short message ignored");
      report(!ChatRules.caps("I live in the USA and NYC", 10, 70), "caps: normal sentence ignored");

      System.out.println("== Spam");
      ChatRules.SpamTracker spam = new ChatRules.SpamTracker();
      long t = 0;
      report(spam.check("Bob", "buy my stuff", t, 3, 30000, 6, 5000) == null, "spam: 1st repeat ok");
      report(spam.check("Bob", "BUY MY STUFF!!", t + 2000, 3, 30000, 6, 5000) == null, "spam: 2nd repeat ok");
      report("repeated message".equals(spam.check("Bob", "buy my stuff", t + 4000, 3, 30000, 6, 5000)), "spam: 3rd repeat flagged");
      report(spam.check("Bob", "buy my stuff", t + 5000, 3, 30000, 6, 5000) == null, "spam: history reset after a flag");
      String flood = null;
      for (int i = 0; i < 6; i++) {
         flood = spam.check("Eve", "msg " + i, 100000 + i * 500, 3, 30000, 6, 5000);
      }

      report("flooding".equals(flood), "spam: 6 messages in 3 s flagged as flooding");
      report(spam.check("Ann", "hello", 0, 3, 30000, 6, 5000) == null && spam.check("Ann", "hello", 40000, 3, 30000, 6, 5000) == null
         && spam.check("Ann", "hello", 80000, 3, 30000, 6, 5000) == null, "spam: repeats far apart ignored");

      System.out.println("== Sender parsing");
      List<Pattern> patterns = SenderParser.compile(List.of(SenderParser.DEFAULT_PATTERNS), (p, e) -> System.out.println("bad pattern " + p + ": " + e));
      sender(patterns, "<Steve> hello there", "Steve", "hello there");
      sender(patterns, "<[VIP] Steve> hello", "Steve", "hello");
      sender(patterns, "Steve: hello: world", "Steve", "hello: world");
      sender(patterns, "[Admin] Alex_99: no griefing", "Alex_99", "no griefing");
      sender(patterns, "[MVP+][Clan] Notch: hi", "Notch", "hi");
      sender(patterns, "§7[§bVIP§7] §fJeb_ §8» §fhey all", "Jeb_", "hey all");
      sender(patterns, "Owner Dinnerbone » welcome", "Dinnerbone", "welcome");
      sender(patterns, "★ MVP Grumm » gg", "Grumm", "gg");
      sender(patterns, "Steve: a » b", "Steve", "a » b");
      sender(patterns, "[Steve -> me] psst", "Steve", "psst");
      sender(patterns, "Steve whispers to you: psst", "Steve", "psst");
      sender(patterns, ".BedrockGuy: hi", ".BedrockGuy", "hi");
      sender(patterns, "Welcome to the server!", null, null);
      sender(patterns, "You have 3 new mails", null, null);

      System.out.println("== Command template");
      String cmd = ChatRules.command("/tempban {user} 3d {reason}", "Steve", "Hate speech (slur)", "x", "m", 2);
      report(cmd.equals("/tempban Steve 3d Hate speech (slur)"), "command: " + cmd);
      cmd = ChatRules.command("/mute {user} 1h {reason} [{count}] \"{word}\"", "St eve;\n/op me", "Spam {user}\n/op me", "a\"b\\c", "msg", 4);
      // Line breaks are what could run a second command; a "/" inside an argument is harmless text.
      report(cmd.equals("/mute Steveopme 1h Spam user /op me [4] \"a b c\"") && cmd.indexOf('\n') < 0,"command: escaped -> " + cmd);
      cmd = ChatRules.command("/warn {user} {message}", "Bob", "r", "w", "x".repeat(400), 1);
      report(cmd.length() <= ChatRules.MAX_COMMAND, "command: long message capped at " + cmd.length() + " chars");
      java.util.Map<String, String> values = new java.util.HashMap<>();
      values.put("player.name", "Steve");
      values.put("player.uuid", "069a79f4-44e9-4726-a5be-fca90e38aaf5");
      values.put("player.violation", "Hate speech (slur)");
      values.put("player.count", "2");
      values.put("player.total", "5");
      values.put("violation.word.masked", "a***e");
      values.put("violation.category", "Slur");
      values.put("violation.time", "14:03:12");
      values.put("violation.date", "2026-11-29");
      values.put("server.ip", "play.example.net");
      values.put("duration", ChatRules.duration("3d, 7d, 30d", 5));
      cmd = ChatRules.command("/tempban {player.name} {duration} {player.violation} #{player.count}/{player.total}", values);
      report(cmd.equals("/tempban Steve 30d Hate speech (slur) #2/5"), "placeholders: long names -> " + cmd);
      cmd = ChatRules.command("/tempban {user} 3d {reason} ({count})", values);
      report(cmd.equals("/tempban Steve 3d Hate speech (slur) (2)"), "placeholders: short aliases -> " + cmd);
      cmd = ChatRules.command("/note {player.uuid} {violation.category} {violation.word.masked} {violation.date} {violation.time} {server.ip}", values);
      report(cmd.equals("/note 069a79f4-44e9-4726-a5be-fca90e38aaf5 Slur a***e 2026-11-29 14:03:12 play.example.net"), "placeholders: misc -> " + cmd);
      cmd = ChatRules.command("/ban {player.nmae} {reasn}", values);
      report(cmd.equals("/ban {player.nmae} {reasn}"), "placeholders: unknown names kept -> " + cmd);
      report(ChatRules.duration("3d, 7d, 30d", 1).equals("3d") && ChatRules.duration("3d, 7d, 30d", 2).equals("7d") && ChatRules.duration("", 1).isEmpty(),
         "duration: escalates 3d -> 7d -> 30d (last repeats)");
      values.put("violation.message", "hi\n/op me §cred");
      cmd = ChatRules.command("/warn {player.name} {violation.message}", values);
      report(cmd.equals("/warn Steve hi /op me red"), "placeholders: message sanitised -> " + cmd);

      System.out.println("== Masking");
      report(StaffMatcher.mask("abcdef").equals("a****f"), "mask abcdef -> " + StaffMatcher.mask("abcdef"));
      report(StaffMatcher.mask("abc").equals("a**"), "mask abc -> " + StaffMatcher.mask("abc"));
      report(StaffMatcher.mask("a.b.c.d!").equals("a******!"), "mask a.b.c.d! -> " + StaffMatcher.mask("a.b.c.d!"));

      System.out.println();
      System.out.println("PASSED " + passed + "  FAILED " + failed);
      System.exit(failed == 0 ? 0 : 1);
   }

   private static void check(StaffMatcher m, String msg, boolean expect) {
      StaffMatcher.Hit hit = m.first(msg);
      report((hit != null) == expect, (expect ? "flag   " : "clean  ") + "\"" + msg + "\" -> " + (hit == null ? "no hit" : hit.term() + " [" + hit.word() + "]"));
   }

   private static void ad(String msg, String expect, List<String> allowed) {
      String got = ChatRules.advert(msg, allowed);
      report(expect == null ? got == null : expect.equals(got), (expect == null ? "clean  " : "flag   ") + "\"" + msg + "\" -> " + got);
   }

   private static void sender(List<Pattern> patterns, String line, String name, String msg) {
      SenderParser.Parsed p = SenderParser.parse(line, patterns);
      boolean ok = name == null ? p == null : p != null && name.equals(p.name()) && msg.equals(p.message());
      report(ok, "\"" + line + "\" -> " + (p == null ? "no sender" : p.name() + " | " + p.message()));
   }

   private static void report(boolean ok, String line) {
      if (ok) {
         passed++;
      } else {
         failed++;
      }

      System.out.println((ok ? "  ok   " : "  FAIL ") + line);
   }
}
