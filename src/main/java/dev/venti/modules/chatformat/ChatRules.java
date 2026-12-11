package dev.venti.modules.chatformat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ChatRules {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   public static final String[] COLOR_MODES = {"None", "Solid", "Gradient"};
   public static final String[] TARGETS = {"Line", "Match"};
   private static final List<Rule> RULES = new ArrayList<>();
   private static volatile Compiled[] compiled = new Compiled[0];
   private static volatile boolean anyHide;
   private static volatile boolean anyStyle;
   private static long fileStamp = Long.MIN_VALUE;
   private static boolean loaded;

   public static final class Rule {
      public String name = "New rule";
      public boolean enabled = true;
      public String match = "";
      public boolean regex;
      public boolean ignoreCase = true;
      public boolean hide;
      public String color = "None";
      public String target = "Line";
      public String from = "#FFD166";
      public String to = "#EF476F";
      public boolean bold;
      public boolean italic;
      public boolean replaceText;
      public String replace = "";
      public String prefix = "";
      public String prefixColor = "#FFD166";

      Rule copy() {
         return GSON.fromJson(GSON.toJson(this), Rule.class);
      }
   }

   private record Compiled(Rule rule, Pattern pattern, int from, int to, int prefixRgb) {
   }

   private ChatRules() {
   }

   public static Path file() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("chat-rules.json");
   }

   public static synchronized List<Rule> rules() {
      ensureLoaded();
      return RULES;
   }

   public static synchronized void ensureLoaded() {
      if (!loaded) {
         loaded = true;
         reload();
      }
   }

   public static synchronized void checkFile() {
      Path path = file();
      long stamp;
      try {
         stamp = Files.isRegularFile(path) ? Files.getLastModifiedTime(path).toMillis() : -1L;
      } catch (IOException e) {
         return;
      }

      if (stamp != fileStamp) {
         reload();
      }
   }

   public static synchronized void reload() {
      loaded = true;
      Path path = file();
      RULES.clear();
      try {
         if (Files.isRegularFile(path)) {
            fileStamp = Files.getLastModifiedTime(path).toMillis();
            JsonElement root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            JsonArray list = root.isJsonArray() ? root.getAsJsonArray() : root.getAsJsonObject().getAsJsonArray("rules");
            if (list != null) {
               for (JsonElement each : list) {
                  try {
                     Rule rule = GSON.fromJson(each, Rule.class);
                     if (rule != null) {
                        clean(rule);
                        RULES.add(rule);
                     }
                  } catch (RuntimeException e) {
                     LOGGER.warn("[Venti] Chat Format: skipping a bad rule in chat-rules.json: {}", e.toString());
                  }
               }
            }
         } else {
            fileStamp = -1L;
         }
      } catch (IOException | RuntimeException e) {
         LOGGER.warn("[Venti] Chat Format: could not read chat-rules.json: {}", e.toString());
      }

      compile();
   }

   private static void clean(Rule rule) {
      rule.name = rule.name == null ? "Rule" : rule.name;
      rule.match = rule.match == null ? "" : rule.match;
      rule.color = rule.color == null ? "None" : rule.color;
      rule.target = rule.target == null ? "Line" : rule.target;
      rule.from = rule.from == null ? "#FFFFFF" : rule.from;
      rule.to = rule.to == null ? rule.from : rule.to;
      rule.replace = rule.replace == null ? "" : rule.replace;
      rule.prefix = rule.prefix == null ? "" : rule.prefix;
      rule.prefixColor = rule.prefixColor == null ? "#FFFFFF" : rule.prefixColor;
   }

   public static synchronized void save() {
      JsonObject root = new JsonObject();
      root.addProperty("help", "Rules restyle chat lines from the server. match: text to look for (regex: true for a Java regex). color: None, Solid or Gradient (from/to), target: Line or Match. hide: true removes the line. replaceText + replace swaps the matched text ($1 works with regex). prefix adds text in front.");
      JsonArray list = new JsonArray();
      for (Rule rule : RULES) {
         list.add(GSON.toJsonTree(rule));
      }

      root.add("rules", list);
      Path path = file();
      try {
         Files.createDirectories(path.getParent());
         Path temp = path.resolveSibling("chat-rules.json.tmp");
         Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
         Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
         fileStamp = Files.getLastModifiedTime(path).toMillis();
      } catch (IOException e) {
         LOGGER.warn("[Venti] Chat Format: could not save chat-rules.json: {}", e.toString());
      }

      compile();
   }

   public static synchronized void compile() {
      List<Compiled> out = new ArrayList<>();
      boolean hide = false;
      boolean style = false;
      for (Rule rule : RULES) {
         if (!rule.enabled || rule.match.isEmpty()) {
            continue;
         }

         Pattern pattern = pattern(rule);
         if (pattern == null) {
            continue;
         }

         out.add(new Compiled(rule, pattern, parse(rule.from, 0xFFFFFF), parse(rule.to, 0xFFFFFF), parse(rule.prefixColor, 0xFFFFFF)));
         if (rule.hide) {
            hide = true;
         } else {
            style = true;
         }
      }

      compiled = out.toArray(new Compiled[0]);
      anyHide = hide;
      anyStyle = style;
   }

   public static String problem(Rule rule) {
      if (rule.match.isEmpty()) {
         return "Type something to match.";
      }

      if (rule.regex) {
         try {
            Pattern.compile(rule.match);
         } catch (PatternSyntaxException e) {
            return "Regex: " + e.getDescription();
         }
      }

      return null;
   }

   private static Pattern pattern(Rule rule) {
      int flags = rule.ignoreCase ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0;
      try {
         return Pattern.compile(rule.regex ? rule.match : Pattern.quote(rule.match), flags);
      } catch (PatternSyntaxException e) {
         return null;
      }
   }

   public static int parse(String hex, int fallback) {
      if (hex == null) {
         return fallback;
      }

      String h = hex.strip().replace("#", "");
      try {
         return (int)(Long.parseLong(h.length() > 6 ? h.substring(h.length() - 6) : h, 16) & 0xFFFFFF);
      } catch (NumberFormatException e) {
         return fallback;
      }
   }

   public static String hex(int rgb) {
      return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
   }

   public static boolean active() {
      return anyHide || anyStyle;
   }

   public static boolean hides(Component message) {
      if (!anyHide || message == null) {
         return false;
      }

      String text = message.getString();
      for (Compiled c : compiled) {
         if (c.rule.hide && c.pattern.matcher(text).find()) {
            return true;
         }
      }

      return false;
   }

   public static Component restyle(Component message) {
      if (!anyStyle || message == null) {
         return message;
      }

      String plain = message.getString();
      boolean any = false;
      for (Compiled c : compiled) {
         if (!c.rule.hide && c.pattern.matcher(plain).find()) {
            any = true;
            break;
         }
      }

      if (!any) {
         return message;
      }

      return apply(message, compiled);
   }

   public static Component preview(Rule rule, Component message) {
      Pattern pattern = rule.match.isEmpty() ? null : pattern(rule);
      if (pattern == null) {
         return message;
      }

      if (rule.hide) {
         return pattern.matcher(message.getString()).find() ? null : message;
      }

      return apply(message, new Compiled[]{new Compiled(rule, pattern, parse(rule.from, 0xFFFFFF), parse(rule.to, 0xFFFFFF), parse(rule.prefixColor, 0xFFFFFF))});
   }

   private static Component apply(Component message, Compiled[] rules) {
      StringBuilder text = new StringBuilder();
      List<Style> styles = new ArrayList<>();
      message.visit((style, part) -> {
         for (int i = 0; i < part.length(); i++) {
            text.append(part.charAt(i));
            styles.add(style);
         }

         return Optional.empty();
      }, Style.EMPTY);
      boolean changed = false;
      for (Compiled c : rules) {
         if (c.rule.hide) {
            continue;
         }

         Matcher m = c.pattern.matcher(text);
         if (!m.find()) {
            continue;
         }

         changed = true;
         List<int[]> ranges = new ArrayList<>();
         if (c.rule.replaceText) {
            m.reset();
            StringBuilder next = new StringBuilder();
            List<Style> nextStyles = new ArrayList<>();
            String replacement = c.rule.regex ? c.rule.replace : Matcher.quoteReplacement(c.rule.replace);
            int last = 0;
            while (m.find()) {
               int before = next.length();
               try {
                  m.appendReplacement(next, replacement);
               } catch (RuntimeException e) {
                  m.appendReplacement(next, Matcher.quoteReplacement(c.rule.replace));
               }

               for (int i = last; i < m.start(); i++) {
                  nextStyles.add(styles.get(i));
               }

               int repStart = before + (m.start() - last);
               Style base = m.start() < styles.size() ? styles.get(m.start()) : styles.isEmpty() ? Style.EMPTY : styles.get(styles.size() - 1);
               for (int i = repStart; i < next.length(); i++) {
                  nextStyles.add(base);
               }

               if (next.length() > repStart) {
                  ranges.add(new int[]{repStart, next.length()});
               }

               last = m.end();
               if (m.end() == m.start()) {
                  break;
               }
            }

            m.appendTail(next);
            for (int i = last; i < text.length() && nextStyles.size() < next.length(); i++) {
               nextStyles.add(styles.get(i));
            }

            while (nextStyles.size() < next.length()) {
               nextStyles.add(Style.EMPTY);
            }

            text.setLength(0);
            text.append(next);
            styles.clear();
            styles.addAll(nextStyles);
         } else {
            m.reset();
            while (m.find()) {
               if (m.end() > m.start()) {
                  ranges.add(new int[]{m.start(), m.end()});
               } else {
                  break;
               }
            }
         }

         if ("Line".equals(c.rule.target)) {
            ranges.clear();
            ranges.add(new int[]{0, text.length()});
         }

         for (int[] range : ranges) {
            paint(text, styles, range[0], range[1], c);
         }

         if (!c.rule.prefix.isEmpty()) {
            String p = c.rule.prefix;
            if (!Character.isWhitespace(p.charAt(p.length() - 1))) {
               p = p + " ";
            }

            Style ps = Style.EMPTY.withColor(TextColor.fromRgb(c.prefixRgb));
            text.insert(0, p);
            for (int i = 0; i < p.length(); i++) {
               styles.add(0, ps);
            }
         }
      }

      if (!changed) {
         return message;
      }

      MutableComponent out = Component.empty();
      int start = 0;
      for (int i = 1; i <= text.length(); i++) {
         if (i == text.length() || !styles.get(i).equals(styles.get(start))) {
            out.append(Component.literal(text.substring(start, i)).withStyle(styles.get(start)));
            start = i;
         }
      }

      return out;
   }

   private static void paint(StringBuilder text, List<Style> styles, int from, int to, Compiled c) {
      int letters = 0;
      for (int i = from; i < to; i++) {
         if (!Character.isLowSurrogate(text.charAt(i)) && !Character.isWhitespace(text.charAt(i))) {
            letters++;
         }
      }

      int index = 0;
      int rgb = c.from;
      for (int i = from; i < to; i++) {
         char ch = text.charAt(i);
         Style style = styles.get(i);
         if (!Character.isLowSurrogate(ch)) {
            if ("Gradient".equals(c.rule.color)) {
               float t = letters <= 1 ? 0.0F : index / (float)(letters - 1);
               rgb = ChatLook.mix(c.from, c.to, Math.min(1.0F, t));
            }

            if (!Character.isWhitespace(ch)) {
               index++;
            }
         }

         if (!"None".equals(c.rule.color)) {
            style = style.withColor(TextColor.fromRgb(rgb));
         }

         if (c.rule.bold) {
            style = style.withBold(true);
         }

         if (c.rule.italic) {
            style = style.withItalic(true);
         }

         styles.set(i, style);
      }
   }
}
