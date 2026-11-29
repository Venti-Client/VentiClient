package dev.venti.modules.staff;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Finds who wrote a chat line that arrived as a system message (servers that reformat chat send it that way, so
 * the signed sender is missing). Each pattern needs a named group {@code name} and should have {@code msg}.
 * Plain Java (no Minecraft classes) so it can be checked offline.
 */
public final class SenderParser {
   /** A Java or Bedrock (Geyser: "." or "*" prefix) player name. */
   private static final String NAME = "(?<name>[.*]?[A-Za-z0-9_]{2,16})";
   public static final String[] DEFAULT_PATTERNS = {
      // <Name> msg, <[Rank] Name> msg
      "^<(?:\\[[^\\]]*\\]\\s*)*(?:[^\\s>]+\\s+)?" + NAME + ">\\s*(?<msg>.+)$",
      // Rank Name » msg, [Rank] Name >> msg, Name ➤ msg (up to three rank words before the name)
      "^(?:[^\\s:»>|]+\\s+){0,3}?" + NAME + "\\s*(?:»|>>|➤|➜|→|\\|)\\s*(?<msg>.+)$",
      // Name: msg, [Rank] Name: msg, [Rank][Clan] Name: msg, Rank Name: msg
      "^(?:\\[[^\\]]*\\]\\s*)*(?:[^\\s:»>|\\[\\]]+\\s+){0,2}?" + NAME + "\\s*:\\s+(?<msg>.+)$",
      // [Name -> me] msg, Name whispers to you: msg
      "^\\[?" + NAME + "\\s*(?:->|→)\\s*(?:me|you)\\]?\\s*:?\\s*(?<msg>.+)$",
      "^" + NAME + " whispers(?: to you)?:\\s*(?<msg>.+)$"
   };
   private static final Pattern FORMATTING = Pattern.compile("§[0-9a-fk-orx]", Pattern.CASE_INSENSITIVE);

   public record Parsed(String name, String message) {
   }

   private SenderParser() {
   }

   /** Compiles the patterns, reporting (and skipping) invalid ones or ones without a "name" group. */
   public static List<Pattern> compile(List<String> sources, BiConsumer<String, String> onError) {
      List<Pattern> out = new ArrayList<>();
      for (String source : sources) {
         if (source == null || source.isBlank()) {
            continue;
         }

         try {
            Pattern p = Pattern.compile(source.strip());
            if (!source.contains("(?<name>")) {
               onError.accept(source, "needs a (?<name>...) group");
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
   public static Parsed parse(String line, List<Pattern> patterns) {
      String text = strip(line);
      for (Pattern p : patterns) {
         Matcher m = p.matcher(text);
         if (m.find()) {
            String name = group(m, "name");
            if (name == null || name.isBlank()) {
               continue;
            }

            String msg = group(m, "msg");
            return new Parsed(name.strip(), msg == null ? text : msg.strip());
         }
      }

      return null;
   }

   private static String group(Matcher m, String name) {
      try {
         return m.group(name);
      } catch (IllegalArgumentException e) {
         return null;
      }
   }

   /** Removes § formatting codes and stray control characters. */
   public static String strip(String text) {
      if (text == null) {
         return "";
      }

      return FORMATTING.matcher(text).replaceAll("").replaceAll("[\\u0000-\\u001f\\u007f]", " ").strip();
   }
}
