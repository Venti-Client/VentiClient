package dev.venti.modules.party;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class WhisperParser {
   private static final String NAME = "(?<name>[.*]?[A-Za-z0-9_]{2,16})";
   private static final String ARROW = "(?:->|→|➜|➡|»|>>)";
   private static final String RANKS = "(?:\\[[^\\]]*\\]\\s*)*";
   public static final String[] DEFAULT_PATTERNS = {
      "^\\[" + RANKS + NAME + "\\s*" + ARROW + "\\s*(?:me|you)\\]\\s*:?\\s*(?<msg>.+)$",
      "^" + RANKS + NAME + "\\s*" + ARROW + "\\s*(?:me|you)\\s*(?::|»|>>)\\s*(?<msg>.+)$",
      "^" + RANKS + NAME + "\\s+whispers(?:\\s+to\\s+you)?\\s*:\\s*(?<msg>.+)$",
      "^From\\s+" + RANKS + NAME + "\\s*:\\s*(?<msg>.+)$",
      "^\\[(?:MSG|PM|DM|Whisper|W)\\]\\s*" + RANKS + NAME + "\\s*(?:" + ARROW + "\\s*(?:me|you)\\s*)?(?::|»|>>|" + ARROW + ")\\s*(?<msg>.+)$"
   };
   public static final String[] BUILTIN_INCOMING = {
      "^From\\s*●\\s*" + RANKS + NAME + "\\s*:\\s*(?<msg>.+)$"
   };
   public static final String[] BUILTIN_OUTGOING = {
      "^To(?:\\s*●\\s*|\\s+)" + RANKS + NAME + "\\s*:\\s*(?<msg>.+)$",
      "^\\[(?:me|you)\\s*" + ARROW + "\\s*" + RANKS + NAME + "\\]\\s*:?\\s*(?<msg>.+)$",
      "^(?:me|you)\\s*" + ARROW + "\\s*" + RANKS + NAME + "\\s*(?::|»|>>)\\s*(?<msg>.+)$",
      "^You\\s+whisper\\s+to\\s+" + RANKS + NAME + "\\s*:\\s*(?<msg>.+)$"
   };
   private static final Pattern FORMATTING = Pattern.compile("§[0-9a-fk-orx]", Pattern.CASE_INSENSITIVE);

   public record Whisper(String sender, String message) {
   }

   private WhisperParser() {
   }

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

   public static String partyBody(String message, String tag) {
      String t = tag == null ? "" : tag.strip();
      String m = strip(message);
      if (t.isEmpty() || m.length() < t.length() || !m.regionMatches(true, 0, t, 0, t.length())) {
         return null;
      }

      return m.substring(t.length()).strip();
   }

   public static String strip(String text) {
      if (text == null) {
         return "";
      }

      return FORMATTING.matcher(text).replaceAll("").replaceAll("[\\u0000-\\u001f\\u007f]", " ").strip();
   }
}
