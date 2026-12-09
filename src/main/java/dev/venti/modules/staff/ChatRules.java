package dev.venti.modules.staff;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ChatRules {
   private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z]+(?:\\.[a-z]+)*)}");
   public static final int MAX_COMMAND = 256;

   private ChatRules() {
   }

   public static final String[] PLACEHOLDERS = {
      "player.name", "player.uuid", "player.violation", "player.count", "player.violations", "player.total", "violation.word",
      "violation.word.masked", "violation.message", "violation.category", "violation.time", "violation.date", "server.ip", "duration"
   };
   public static final Map<String, String> ALIASES = Map.of(
      "user", "player.name", "reason", "player.violation", "word", "violation.word", "message", "violation.message", "count", "player.count"
   );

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

   public static String command(String template, String user, String reason, String word, String message, int count) {
      return command(template, Map.of(
         "player.name", user == null ? "" : user, "player.violation", reason == null ? "" : reason, "violation.word", word == null ? "" : word,
         "violation.message", message == null ? "" : message, "player.count", Integer.toString(count)
      ));
   }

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
