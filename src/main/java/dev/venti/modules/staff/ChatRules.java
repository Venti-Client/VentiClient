package dev.venti.modules.staff;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The punishment command builder: placeholders, sanitising and escalating durations. Plain Java so it can be checked offline. */
public final class ChatRules {
   private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z]+(?:\\.[a-z]+)*)}");
   /** Most servers cut commands at 256 characters. */
   public static final int MAX_COMMAND = 256;

   private ChatRules() {
   }

   // ---- commands ----

   /** Every placeholder name, in the order the help line lists them; the short names are aliases. */
   public static final String[] PLACEHOLDERS = {
      "player.name", "player.uuid", "player.violation", "player.count", "player.violations", "player.total", "violation.word",
      "violation.word.masked", "violation.message", "violation.category", "violation.time", "violation.date", "server.ip", "duration"
   };
   /** Short names kept from the first version, mapped to the long ones. */
   public static final Map<String, String> ALIASES = Map.of(
      "user", "player.name", "reason", "player.violation", "word", "violation.word", "message", "violation.message", "count", "player.count"
   );

   /**
    * Fills {@code {name}} placeholders from {@code values} in one pass (so a value can't inject another placeholder).
    * Unknown names stay as written so typos are visible. Each value is cleaned so it can't break the command: names
    * keep only name characters, numbers only digits, text loses line breaks, section signs, quotes, backslashes and
    * braces and is cut to a sensible length. The whole command is cut to 256 characters.
    */
   public static String command(String template, Map<String, String> values) {
      Matcher m = PLACEHOLDER.matcher(template == null ? "" : template);
      StringBuilder out = new StringBuilder();
      while (m.find()) {
         String key = ALIASES.getOrDefault(m.group(1), m.group(1));
         String raw = values.get(key);
         String value = raw == null ? m.group() : clean(key, raw);
         m.appendReplacement(out, Matcher.quoteReplacement(value));
      }

      m.appendTail(out);
      String result = out.toString().replaceAll("[\\r\\n\\u0000-\\u001f\\u007f§]", " ").replaceAll(" {2,}", " ").strip();
      return result.length() > MAX_COMMAND ? result.substring(0, MAX_COMMAND).strip() : result;
   }

   private static String clean(String key, String raw) {
      return switch (key) {
         case "player.name" -> cleanName(raw);
         case "player.uuid" -> raw.replaceAll("[^0-9a-fA-F-]", "");
         case "player.count", "player.violations", "player.total" -> raw.replaceAll("[^0-9]", "");
         case "duration" -> raw.replaceAll("[^A-Za-z0-9]", "");
         case "violation.message" -> cleanText(raw, 120);
         case "violation.word", "violation.word.masked" -> cleanText(raw, 48);
         default -> cleanText(raw, 100);
      };
   }

   /** Short form kept for the offline check: fills only the five original names. */
   public static String command(String template, String user, String reason, String word, String message, int count) {
      return command(template, Map.of(
         "player.name", user == null ? "" : user, "player.violation", reason == null ? "" : reason, "violation.word", word == null ? "" : word,
         "violation.message", message == null ? "" : message, "player.count", Integer.toString(count)
      ));
   }

   /**
    * Picks the duration for a player's nth offence from a list like "3d, 7d, 30d"; past the end the last one repeats.
    * Blank list: empty string.
    */
   public static String duration(String list, int offence) {
      if (list == null || list.isBlank()) {
         return "";
      }

      String[] steps = list.split("[,\\s]+");
      List<String> clean = new ArrayList<>();
      for (String step : steps) {
         if (!step.isBlank()) {
            clean.add(step.strip());
         }
      }

      return clean.isEmpty() ? "" : clean.get(Math.max(0, Math.min(clean.size() - 1, offence - 1)));
   }

   /** Minecraft name characters only (plus the "." or "*" prefix Bedrock players get on Geyser servers). */
   public static String cleanName(String name) {
      return name == null ? "" : name.replaceAll("[^A-Za-z0-9_.*]", "");
   }

   public static String cleanText(String text, int max) {
      if (text == null) {
         return "";
      }

      String s = text.replaceAll("§.?", "").replaceAll("[\\r\\n\\t\\u0000-\\u001f\\u007f\"\\\\{}]", " ").replaceAll("\\s{2,}", " ").strip();
      while (s.startsWith("/")) {
         s = s.substring(1).strip();
      }

      return s.length() > max ? s.substring(0, max).strip() : s;
   }
}
