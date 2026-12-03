import dev.venti.modules.commands.CommandLine;
import dev.venti.modules.commands.CommandSpec;
import dev.venti.modules.party.PartyText;
import dev.venti.modules.party.SendQueue;
import dev.venti.modules.party.WhisperParser;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/** Offline check for Party & Whispers: whisper formats, the Party Tag, argument parsing and send spacing. */
public final class PartyCheck {
   private static int passed;
   private static int failed;

   public static void main(String[] args) {
      List<Pattern> patterns = WhisperParser.compile(Arrays.asList(WhisperParser.DEFAULT_PATTERNS), (s, e) -> fail("pattern compiles: " + s + " (" + e + ")"));
      check("all default patterns compile", patterns.size() == WhisperParser.DEFAULT_PATTERNS.length);

      // {line, sender, message} (null sender: must not be read as a whisper)
      String[][] lines = {
         {"[Steve -> me] hello there", "Steve", "hello there"},
         {"[Steve → me] hi", "Steve", "hi"},
         {"§6[§cSteve §6-> §cme§6] §fyo", "Steve", "yo"},
         {"[[Admin] Steve -> me] hey", "Steve", "hey"},
         {"Steve whispers to you: psst", "Steve", "psst"},
         {"Steve whispers: psst", "Steve", "psst"},
         {"[VIP] Alex_2 whispers to you: x y", "Alex_2", "x y"},
         {"From Steve: hello", "Steve", "hello"},
         {"From [MVP+] Notch: hi there", "Notch", "hi there"},
         {"Steve -> me: hey", "Steve", "hey"},
         {"Steve → you » hey", "Steve", "hey"},
         {"[MSG] Steve » hey", "Steve", "hey"},
         {"[PM] Steve: hey", "Steve", "hey"},
         {"[Steve -> me] [PC] party time", "Steve", "[PC] party time"},
         {"[.BedrockGuy -> me] hi", ".BedrockGuy", "hi"},
         // Not whispers:
         {"<Steve> hello", null, null},
         {"Steve: hello everyone", null, null},
         {"[me -> Steve] my own whisper", null, null},
         {"me -> Steve: my own whisper", null, null},
         {"From now on: be nice", null, null},
         {"Steve joined the game", null, null},
         {"To Steve: outgoing", null, null},
         {"", null, null},
      };
      for (String[] c : lines) {
         WhisperParser.Whisper w = WhisperParser.parse(c[0], patterns);
         if (c[1] == null) {
            check("not a whisper: \"" + c[0] + "\"", w == null);
         } else {
            check("whisper: \"" + c[0] + "\" -> " + c[1] + " / " + c[2], w != null && w.sender().equals(c[1]) && w.message().equals(c[2]));
         }
      }

      List<String> errors = new ArrayList<>();
      WhisperParser.compile(List.of("(", "^no groups$", "^(?<name>\\w+): (?<msg>.+)$"), (s, e) -> errors.add(s));
      check("bad custom patterns are reported", errors.equals(List.of("(", "^no groups$")));

      // Party Tag
      check("tag: [PC] hi -> hi", "hi".equals(WhisperParser.partyBody("[PC] hi", "[PC]")));
      check("tag: any case", "hi".equals(WhisperParser.partyBody("[pc] hi", "[PC]")));
      check("tag: formatting stripped", "hi".equals(WhisperParser.partyBody("§b[PC]§r hi", "[PC]")));
      check("tag: not at start", WhisperParser.partyBody("hi [PC]", "[PC]") == null);
      check("tag: plain whisper", WhisperParser.partyBody("hello", "[PC]") == null);
      check("tag: blank tag means no party", WhisperParser.partyBody("[PC] hi", " ") == null);
      check("tag: custom tag", "go".equals(WhisperParser.partyBody("#party go", "#party")));
      check("tagged()", "[PC] hello".equals(PartyText.tagged("[PC]", " hello ")));

      // Arguments
      check("split: player and message", Arrays.equals(PartyText.splitTarget("Steve  hello  there "), new String[]{"Steve", "hello  there"}));
      check("split: quotes kept in the message", Arrays.equals(PartyText.splitTarget("Steve don't \"quote\""), new String[]{"Steve", "don't \"quote\""}));
      check("split: no message", PartyText.splitTarget("Steve") == null);
      check("split: empty", PartyText.splitTarget("  ") == null);
      CommandLine line = CommandLine.parse("w Steve hi there");
      check("-w parses to whisper", line != null && CommandSpec.find(line.name()).name().equals("whisper") && line.rest().equals("Steve hi there"));
      check("aliases", CommandSpec.find("msg").name().equals("whisper") && CommandSpec.find("tell").name().equals("whisper")
         && CommandSpec.find("r").name().equals("reply") && CommandSpec.find("p").name().equals("party") && CommandSpec.find("pc").name().equals("partychat")
         && CommandSpec.find("partychat").name().equals("partychat") && CommandSpec.find("whisper").name().equals("whisper"));
      check("on/off", PartyText.onOff("on") == Boolean.TRUE && PartyText.onOff("OFF") == Boolean.FALSE && PartyText.onOff("hello") == null);

      // Command building
      check("command: default msg", PartyText.whisper("msg", "Steve", "hi").command().equals("msg Steve hi"));
      check("command: leading slash and extra words dropped", PartyText.whisper(" /w extra", "Steve", "hi").command().equals("w Steve hi"));
      check("command: blank setting", PartyText.whisper("", "Steve", "hi").command().equals("msg Steve hi"));
      PartyText.Built longOne = PartyText.whisper("msg", "Steve", "x".repeat(400));
      check("command: shortened to fit 256 with /", longOne.shortened() && longOne.command().length() == 255);
      check("command: short not shortened", !PartyText.whisper("msg", "Steve", "x".repeat(200)).shortened());

      // Recipients
      PartyText.Plan plan = PartyText.plan(List.of("steve", "Alex", "Gone", "Me"), List.of("Steve", "Alex", "Me", "Other"), "me", 10);
      check("plan: online members, tab spelling, not you", plan.send().equals(List.of("Steve", "Alex")));
      check("plan: offline skipped", plan.offline().equals(List.of("Gone")));
      List<String> many = new ArrayList<>();
      for (int i = 0; i < 14; i++) {
         many.add("P" + i);
      }

      PartyText.Plan capped = PartyText.plan(many, many, "Me", 10);
      check("plan: cap of 10", capped.send().size() == 10 && capped.overCap().size() == 4);

      // Send queue spacing
      SendQueue q = new SendQueue();
      for (int i = 0; i < 4; i++) {
         q.add("msg P" + i + " hi");
      }

      List<Long> sentAt = new ArrayList<>();
      for (long t = 1000; t <= 4000 && q.size() > 0; t += 50) {
         if (q.poll(t, 400) != null) {
            sentAt.add(t);
         }
      }

      check("queue: first sends at once", !sentAt.isEmpty() && sentAt.get(0) == 1000L);
      boolean spaced = sentAt.size() == 4;
      for (int i = 1; i < sentAt.size(); i++) {
         spaced &= sentAt.get(i) - sentAt.get(i - 1) >= 400;
      }

      check("queue: 4 sends spaced >= 400 ms " + sentAt, spaced);
      check("queue: nothing more", q.poll(10_000, 400) == null);
      SendQueue full = new SendQueue();
      for (int i = 0; i < SendQueue.CAPACITY; i++) {
         full.add("x");
      }

      check("queue: capacity", full.fits(0) && !full.fits(1));
      q.expectEcho("Steve", "[PC] hi", 0);
      check("echo: other text not taken", !q.takeEcho("Steve", "[PC] bye", 100));
      check("echo: taken once", q.takeEcho("steve", "[PC] hi", 100) && !q.takeEcho("Steve", "[PC] hi", 200));
      q.expectEcho("Steve", "[PC] hi", 0);
      check("echo: server line", q.takeEchoLine("[me -> Steve] [PC] hi", 100));
      q.expectEcho("Steve", "[PC] hi", 0);
      check("echo: expires", !q.takeEcho("Steve", "[PC] hi", 60_000));

      // Completion
      List<String> players = List.of("Friend1", "Alex", "Steve");
      check("complete: -w offers players (friends first)", CommandSpec.complete("w ", List.of(), List.of(), players, List.of(), List.of()).equals(players));
      check("complete: -w St", CommandSpec.complete("w St", List.of(), List.of(), players, List.of(), List.of()).equals(List.of("Steve")));
      check("complete: -party actions", CommandSpec.complete("party ", List.of(), List.of(), players, List.of(), List.of()).equals(CommandSpec.PARTY_ACTIONS));
      check("complete: -party add skips members", CommandSpec.complete("p add ", List.of(), List.of(), players, List.of(), List.of("alex")).equals(List.of("Friend1", "Steve")));
      check("complete: -party remove offers members", CommandSpec.complete("party remove ", List.of(), List.of(), players, List.of(), List.of("Zed", "Alex")).equals(List.of("Zed", "Alex")));
      check("complete: command names include pc", CommandSpec.complete("part", List.of(), List.of()).containsAll(List.of("party", "partychat")));

      System.out.println(passed + " passed, " + failed + " failed");
      if (failed > 0) {
         System.exit(1);
      }
   }

   private static void check(String what, boolean ok) {
      if (ok) {
         passed++;
      } else {
         fail(what);
      }
   }

   private static void fail(String what) {
      failed++;
      System.out.println("FAIL " + what);
   }
}
