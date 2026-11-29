package dev.venti.modules.staff;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The non-word checks (advertising, caps, spam) and the punishment command builder. Plain Java (no Minecraft
 * classes) so it can be checked offline.
 */
public final class ChatRules {
   /** A dot between domain labels: "." or " . ", "(dot)", "[dot]", " dot ". A lone ". " (end of a sentence) is not one. */
   private static final String DOT = "(?:\\s*[(\\[{]\\s*dot\\s*[)\\]}]\\s*|\\s+dot\\s+|\\s+\\.\\s+|\\.)";
   private static final String TLD = "(?:com|net|org|gg|io|me|co|us|uk|de|eu|xyz|club|fun|pl|ru|tk|ml|ga|cf|gq|cc|tv|ly|to|world|online|site"
      + "|store|games?|network|nl|fr|es|ca|au|br|pro|biz|info|host|space|live|lol|top|win|shop|app|dev|mc|land|gl|su|ws|ink|ovh|sh|one|link)";
   private static final Pattern DOMAIN = Pattern.compile(
      "(?<![a-z0-9-])((?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?" + DOT + ")+" + TLD + ")(?![a-z0-9-])(?::\\d{2,5})?"
   );
   private static final Pattern IP = Pattern.compile(
      "(?<![\\d.])(\\d{1,3})\\s*(?:\\.|\\(dot\\)|\\[dot\\]|\\sdot\\s)\\s*(\\d{1,3})\\s*(?:\\.|\\(dot\\)|\\[dot\\]|\\sdot\\s)\\s*(\\d{1,3})"
         + "\\s*(?:\\.|\\(dot\\)|\\[dot\\]|\\sdot\\s)\\s*(\\d{1,3})(?![\\d.]*\\d)(?::\\d{2,5})?"
   );
   private static final Pattern INVITE = Pattern.compile(
      "(?:discord(?:app)?\\s*(?:\\.|\\(dot\\)|\\sdot\\s)\\s*(?:gg|com\\s*/\\s*invite|io|me|li)|dsc\\s*\\.\\s*gg|discord\\s+gg)\\s*/\\s*[a-z0-9-]{2,}"
   );
   private static final Pattern DOT_WORD = Pattern.compile("\\s*[(\\[{]\\s*dot\\s*[)\\]}]\\s*|\\s+dot\\s+");
   private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z]+(?:\\.[a-z]+)*)}");
   /** Most servers cut commands at 256 characters. */
   public static final int MAX_COMMAND = 256;

   private ChatRules() {
   }

   // ---- advertising ----

   /**
    * The first advert in the text (a Discord invite, an IP address or a domain), normalized ("play.example.net"),
    * or null. Domains equal to or under an allowed host are skipped.
    */
   public static String advert(String text, Collection<String> allowedHosts) {
      String lower = text.toLowerCase(Locale.ROOT);
      Matcher invite = INVITE.matcher(lower);
      if (invite.find()) {
         return invite.group().replaceAll("\\s+", "");
      }

      Matcher ip = IP.matcher(lower);
      while (ip.find()) {
         boolean valid = true;
         for (int g = 1; g <= 4; g++) {
            valid &= Integer.parseInt(ip.group(g)) <= 255;
         }

         String address = ip.group(1) + "." + ip.group(2) + "." + ip.group(3) + "." + ip.group(4);
         if (valid && !allowed(address, allowedHosts)) {
            return address;
         }
      }

      Matcher domain = DOMAIN.matcher(lower);
      while (domain.find()) {
         String host = DOT_WORD.matcher(domain.group(1)).replaceAll(".").replaceAll("\\s+", "");
         if (!allowed(host, allowedHosts)) {
            return host;
         }
      }

      return null;
   }

   private static boolean allowed(String host, Collection<String> allowedHosts) {
      for (String entry : allowedHosts) {
         String a = entry == null ? "" : entry.strip().toLowerCase(Locale.ROOT);
         if (!a.isEmpty() && (host.equals(a) || host.endsWith("." + a))) {
            return true;
         }
      }

      return false;
   }

   /** "mc.example.co.uk:25565" becomes "example.co.uk": the part a server owns, so all its subdomains are allowed. */
   public static String baseDomain(String address) {
      if (address == null) {
         return "";
      }

      String host = address.strip().toLowerCase(Locale.ROOT);
      int colon = host.lastIndexOf(':');
      if (colon > 0 && host.indexOf(':') == colon) {
         host = host.substring(0, colon);
      }

      if (host.endsWith(".")) {
         host = host.substring(0, host.length() - 1);
      }

      if (host.matches("[\\d.]+")) {
         return host;
      }

      String[] labels = host.split("\\.");
      if (labels.length <= 2) {
         return host;
      }

      String second = labels[labels.length - 2];
      int keep = labels.length >= 3 && (second.equals("co") || second.equals("com") || second.equals("net") || second.equals("org") || second.equals("ac")) ? 3 : 2;
      StringBuilder b = new StringBuilder();
      for (int i = labels.length - keep; i < labels.length; i++) {
         b.append(b.length() == 0 ? "" : ".").append(labels[i]);
      }

      return b.toString();
   }

   // ---- caps ----

   /** Whether at least {@code percent}% of the letters are capitals, counting only messages with {@code minLetters} letters. */
   public static boolean caps(String text, int minLetters, float percent) {
      int letters = 0;
      int upper = 0;
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (Character.isLetter(c)) {
            letters++;
            if (Character.isUpperCase(c)) {
               upper++;
            }
         }
      }

      return letters >= Math.max(1, minLetters) && upper * 100.0F >= percent * letters;
   }

   // ---- spam ----

   /** Recent messages per player, for repeated-message and flood checks. */
   public static final class SpamTracker {
      private record Entry(long time, String norm) {
      }

      private final Map<String, ArrayDeque<Entry>> recent = new HashMap<>();

      /**
       * Records the message and returns "repeated message", "flooding" or null. After a hit the player's history
       * is cleared, so one spam wave is flagged once per threshold instead of on every following line.
       */
      public String check(String player, String text, long now, int repeatCount, long repeatWindow, int floodCount, long floodWindow) {
         String key = player.toLowerCase(Locale.ROOT);
         ArrayDeque<Entry> list = this.recent.computeIfAbsent(key, k -> new ArrayDeque<>());
         long keep = Math.max(repeatWindow, floodWindow);
         while (!list.isEmpty() && now - list.peekFirst().time > keep) {
            list.pollFirst();
         }

         String norm = normalize(text);
         list.addLast(new Entry(now, norm));
         while (list.size() > 64) {
            list.pollFirst();
         }

         int same = 0;
         int inFlood = 0;
         for (Entry e : list) {
            if (now - e.time <= repeatWindow && e.norm.equals(norm)) {
               same++;
            }

            if (now - e.time <= floodWindow) {
               inFlood++;
            }
         }

         String hit = repeatCount >= 2 && same >= repeatCount ? "repeated message" : floodCount >= 2 && inFlood >= floodCount ? "flooding" : null;
         if (hit != null) {
            list.clear();
         }

         if (this.recent.size() > 512) {
            Iterator<Map.Entry<String, ArrayDeque<Entry>>> it = this.recent.entrySet().iterator();
            while (it.hasNext()) {
               ArrayDeque<Entry> q = it.next().getValue();
               if (q.isEmpty() || now - q.peekLast().time > keep) {
                  it.remove();
               }
            }
         }

         return hit;
      }

      public void clear() {
         this.recent.clear();
      }

      /** Lower case letters and digits with repeats collapsed, so "hiii!!" and "HI" count as the same message. */
      static String normalize(String text) {
         StringBuilder b = new StringBuilder();
         char prev = 0;
         for (char c : text.toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isLetterOrDigit(c) && c != prev) {
               b.append(c);
               prev = c;
            }
         }

         return b.length() == 0 ? text.strip() : b.toString();
      }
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
