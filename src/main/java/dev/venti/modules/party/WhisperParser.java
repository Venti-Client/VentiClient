package dev.venti.modules.party;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Reads incoming private messages in the formats servers use (vanilla's is handled from its translation key) and
 * spots the Party Tag. Plain Java (no Minecraft classes) so it can be checked offline: tools/party-check.
 */
public final class WhisperParser {
   /** A Java or Bedrock (Geyser: "." or "*" prefix) player name. */
   private static final String NAME = "(?<name>[.*]?[A-Za-z0-9_]{2,16})";
   private static final String ARROW = "(?:->|→|➜|➡|»|>>)";
   /** Optional rank tags before a name: "[Admin] ", "[MVP+] ". */
   private static final String RANKS = "(?:\\[[^\\]]*\\]\\s*)*";
   public static final String[] DEFAULT_PATTERNS = {
      // [Name -> me] msg, [[Admin] Name → me] msg (Essentials, many proxies)
      "^\\[" + RANKS + NAME + "\\s*" + ARROW + "\\s*(?:me|you)\\]\\s*:?\\s*(?<msg>.+)$",
      // Name -> me: msg, Name → you » msg
      "^" + RANKS + NAME + "\\s*" + ARROW + "\\s*(?:me|you)\\s*(?::|»|>>)\\s*(?<msg>.+)$",
      // Name whispers to you: msg, [Rank] Name whispers: msg
      "^" + RANKS + NAME + "\\s+whispers(?:\\s+to\\s+you)?\\s*:\\s*(?<msg>.+)$",
      // From Name: msg, From [MVP+] Name: msg (Hypixel style)
      "^From\\s+" + RANKS + NAME + "\\s*:\\s*(?<msg>.+)$",
      // [MSG] Name » msg, [PM] Name: msg, [Whisper] Name -> me: msg
      "^\\[(?:MSG|PM|DM|Whisper|W)\\]\\s*" + RANKS + NAME + "\\s*(?:" + ARROW + "\\s*(?:me|you)\\s*)?(?::|»|>>|" + ARROW + ")\\s*(?<msg>.+)$"
   };
   private static final Pattern FORMATTING = Pattern.compile("§[0-9a-fk-orx]", Pattern.CASE_INSENSITIVE);

   /** A whisper: who sent it and what it says. */
   public record Whisper(String sender, String message) {
   }

   private WhisperParser() {
   }

   /** Compiles the patterns, reporting (and skipping) invalid ones and ones without a "name" and "msg" group. */
   public static List<Pattern> compile(List<String> sources, BiConsumer<String, String> onError) {
      List<Pattern> out = new ArrayList<>();
      for (String source : sources) {
         if (source == null || source.isBlank()) {
            continue;
         }

         try {
            Pattern p = Pattern.compile(source.strip(), Pattern.CASE_INSENSITIVE);
            if (!source.contains("(?<name>") || !source.contains("(?<msg>")) {
               onError.accept(source, "needs (?<name>...) and (?<msg>...) groups");
               continue;
            }

            out.add(p);
         } catch (PatternSyntaxException e) {
            onError.accept(source, e.getDescription());
         }
      }

      return out;
   }

   /** The first pattern that matches the (formatting-stripped) line, or null. */
   public static Whisper parse(String line, List<Pattern> patterns) {
      String text = strip(line);
      if (text.isEmpty()) {
         return null;
      }

      for (Pattern p : patterns) {
         Matcher m = p.matcher(text);
         if (m.find()) {
            String name = m.group("name");
            String msg = m.group("msg");
            if (name == null || msg == null || msg.isBlank() || isPronoun(name)) {
               continue;
            }

            return new Whisper(name.strip(), msg.strip());
         }
      }

      return null;
   }

   private static boolean isPronoun(String name) {
      String n = name.strip().toLowerCase(Locale.ROOT);
      return n.equals("me") || n.equals("you");
   }

   /**
    * The party message inside a whisper that starts with the Party Tag ("[PC] hi" gives "hi"), or null when it is an
    * ordinary whisper. The tag is matched without case; a blank tag means nothing is party chat.
    */
   public static String partyBody(String message, String tag) {
      String t = tag == null ? "" : tag.strip();
      String m = strip(message);
      if (t.isEmpty() || m.length() < t.length() || !m.regionMatches(true, 0, t, 0, t.length())) {
         return null;
      }

      return m.substring(t.length()).strip();
   }

   /** Removes § formatting codes and stray control characters. */
   public static String strip(String text) {
      if (text == null) {
         return "";
      }

      return FORMATTING.matcher(text).replaceAll("").replaceAll("[\\u0000-\\u001f\\u007f]", " ").strip();
   }
}
