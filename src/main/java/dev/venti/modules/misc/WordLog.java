package dev.venti.modules.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class WordLog {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
   private static final DateTimeFormatter TODAY = DateTimeFormatter.ofPattern("HH:mm:ss");
   private static final DateTimeFormatter OLDER = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH);
   private final Path file = FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("word-counter.json");
   private final Map<String, Stats> words = new LinkedHashMap<>();
   private final List<Entry> entries = new ArrayList<>();
   private boolean loaded;
   private boolean dirty;
   private long changedAt;
   private int version;

   record Entry(long time, String sender, String word, String text, String server) {
   }

   static final class Stats {
      final String word;
      int total;
      final Map<String, Integer> players = new LinkedHashMap<>();

      Stats(String word) {
         this.word = word;
      }

      List<Map.Entry<String, Integer>> top(int limit) {
         List<Map.Entry<String, Integer>> list = new ArrayList<>(this.players.entrySet());
         list.sort((a, b) -> {
            int byCount = Integer.compare(b.getValue(), a.getValue());
            return byCount != 0 ? byCount : a.getKey().compareToIgnoreCase(b.getKey());
         });
         return list.size() > limit ? list.subList(0, limit) : list;
      }
   }

   void ensureLoaded() {
      if (this.loaded) {
         return;
      }

      this.loaded = true;
      this.words.clear();
      this.entries.clear();
      if (!Files.isRegularFile(this.file)) {
         return;
      }

      try {
         JsonObject root = JsonParser.parseString(Files.readString(this.file, StandardCharsets.UTF_8)).getAsJsonObject();
         if (root.has("words")) {
            for (JsonElement e : root.getAsJsonArray("words")) {
               try {
                  JsonObject o = e.getAsJsonObject();
                  String word = o.get("word").getAsString();
                  Stats stats = new Stats(word);
                  stats.total = o.has("total") ? o.get("total").getAsInt() : 0;
                  if (o.has("players")) {
                     for (Map.Entry<String, JsonElement> p : o.getAsJsonObject("players").entrySet()) {
                        stats.players.put(p.getKey(), p.getValue().getAsInt());
                     }
                  }

                  this.words.put(key(word), stats);
               } catch (RuntimeException ignored) {
               }
            }
         }

         if (root.has("log")) {
            for (JsonElement e : root.getAsJsonArray("log")) {
               try {
                  JsonObject o = e.getAsJsonObject();
                  this.entries.add(new Entry(
                     o.get("time").getAsLong(), text(o, "sender"), text(o, "word"), text(o, "text"), text(o, "server")
                  ));
               } catch (RuntimeException ignored) {
               }
            }
         }
      } catch (IOException | RuntimeException e) {
         LOGGER.warn("[Venti] Could not read {}: {}", this.file, e.toString());
      }

      this.entries.sort((a, b) -> Long.compare(a.time, b.time));
      this.version++;
   }

   private static String text(JsonObject o, String key) {
      return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
   }

   static String key(String word) {
      return word.strip().toLowerCase(Locale.ROOT);
   }

   int record(String word, String sender, String text, String server, int keep) {
      this.ensureLoaded();
      Stats stats = this.words.computeIfAbsent(key(word), k -> new Stats(word));
      stats.total++;
      stats.players.merge(sender, 1, Integer::sum);
      this.entries.add(new Entry(System.currentTimeMillis(), sender, word, text, server));
      this.trim(keep);
      this.changed();
      return stats.total;
   }

   void trim(int keep) {
      int over = this.entries.size() - Math.max(1, keep);
      if (over > 0) {
         this.entries.subList(0, over).clear();
         this.changed();
      }
   }

   Stats stats(String word) {
      this.ensureLoaded();
      return this.words.get(key(word));
   }

   List<Stats> stats() {
      this.ensureLoaded();
      List<Stats> list = new ArrayList<>(this.words.values());
      list.sort((a, b) -> Integer.compare(b.total, a.total));
      return list;
   }

   List<Entry> entries() {
      this.ensureLoaded();
      return Collections.unmodifiableList(this.entries);
   }

   void clearLog() {
      this.ensureLoaded();
      this.entries.clear();
      this.changed();
   }

   void resetCounts() {
      this.ensureLoaded();
      this.words.clear();
      this.changed();
   }

   int version() {
      return this.version;
   }

   private void changed() {
      this.dirty = true;
      this.changedAt = System.currentTimeMillis();
      this.version++;
   }

   void tick() {
      if (this.dirty && System.currentTimeMillis() - this.changedAt > 1500L) {
         this.saveNow();
      }
   }

   void saveNow() {
      if (!this.dirty) {
         return;
      }

      this.dirty = false;
      JsonObject root = new JsonObject();
      root.addProperty("version", 1);
      JsonArray words = new JsonArray();
      for (Stats stats : this.words.values()) {
         JsonObject o = new JsonObject();
         o.addProperty("word", stats.word);
         o.addProperty("total", stats.total);
         JsonObject players = new JsonObject();
         stats.players.forEach(players::addProperty);
         o.add("players", players);
         words.add(o);
      }

      root.add("words", words);
      JsonArray log = new JsonArray();
      for (Entry entry : this.entries) {
         JsonObject o = new JsonObject();
         o.addProperty("time", entry.time);
         o.addProperty("sender", entry.sender);
         o.addProperty("word", entry.word);
         o.addProperty("text", entry.text);
         o.addProperty("server", entry.server);
         log.add(o);
      }

      root.add("log", log);
      try {
         Files.createDirectories(this.file.getParent());
         Path tmp = this.file.resolveSibling(this.file.getFileName() + ".tmp");
         Files.writeString(tmp, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root), StandardCharsets.UTF_8);
         Files.move(tmp, this.file, StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException e) {
         LOGGER.warn("[Venti] Could not save {}: {}", this.file, e.toString());
      }
   }

   Path export() throws IOException {
      this.ensureLoaded();
      Path out = this.file.resolveSibling("word-counter-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now()) + ".txt");
      StringBuilder b = new StringBuilder();
      b.append("Venti Word Counter\n\nTotals\n");
      for (Stats stats : this.stats()) {
         b.append("  ").append(stats.word).append(": ").append(stats.total).append('\n');
         for (Map.Entry<String, Integer> p : stats.top(10)) {
            b.append("      ").append(p.getKey()).append(": ").append(p.getValue()).append('\n');
         }
      }

      b.append("\nLog (").append(this.entries.size()).append(" messages, newest first)\n");
      for (int i = this.entries.size() - 1; i >= 0; i--) {
         Entry e = this.entries.get(i);
         b.append(stamp(e.time)).append("  [").append(e.word).append("]  ").append(e.sender);
         if (!e.server.isBlank()) {
            b.append(" @ ").append(e.server);
         }

         b.append(": ").append(e.text).append('\n');
      }

      Files.createDirectories(out.getParent());
      Files.writeString(out, b.toString(), StandardCharsets.UTF_8);
      return out;
   }

   static String shortStamp(long time) {
      LocalDateTime at = LocalDateTime.ofInstant(Instant.ofEpochMilli(time), ZoneId.systemDefault());
      boolean today = at.toLocalDate().equals(LocalDateTime.now().toLocalDate());
      return (today ? TODAY : OLDER).format(at);
   }

   static String stamp(long time) {
      return STAMP.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(time), ZoneId.systemDefault()));
   }
}
