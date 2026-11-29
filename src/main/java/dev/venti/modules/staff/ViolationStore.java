package dev.venti.modules.staff;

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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Every violation (oldest first), saved to config/venti/staff-violations.json a moment after each change. */
final class ViolationStore {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private final Path file = FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("staff-violations.json");
   private final List<Violation> all = new ArrayList<>();
   private final Map<String, Integer> counts = new HashMap<>();
   private long nextId = 1L;
   private boolean dirty;
   private long changedAt;
   private int version;

   void load() {
      this.all.clear();
      if (Files.isRegularFile(this.file)) {
         try {
            JsonObject root = JsonParser.parseString(Files.readString(this.file, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray list = root.has("violations") ? root.getAsJsonArray("violations") : new JsonArray();
            for (JsonElement e : list) {
               try {
                  Violation v = GSON.fromJson(e, Violation.class);
                  if (v != null && v.player != null && v.category != null) {
                     v.status = v.status == null ? Violation.Status.OPEN : v.status;
                     v.word = v.word == null ? "" : v.word;
                     v.message = v.message == null ? "" : v.message;
                     v.detail = v.detail == null ? "" : v.detail;
                     v.server = v.server == null ? "" : v.server;
                     this.all.add(v);
                     this.nextId = Math.max(this.nextId, v.id + 1L);
                  }
               } catch (RuntimeException ignored) {
               }
            }
         } catch (IOException | RuntimeException e) {
            LOGGER.warn("[Venti] Could not read {}: {}", this.file, e.toString());
         }
      }

      this.all.sort((a, b) -> Long.compare(a.time, b.time));
      this.changed();
      this.dirty = false;
   }

   List<Violation> all() {
      return Collections.unmodifiableList(this.all);
   }

   Violation newest() {
      return this.all.isEmpty() ? null : this.all.get(this.all.size() - 1);
   }

   Violation byId(long id) {
      for (int i = this.all.size() - 1; i >= 0; i--) {
         if (this.all.get(i).id == id) {
            return this.all.get(i);
         }
      }

      return null;
   }

   void add(Violation v, int keep) {
      v.id = this.nextId++;
      this.all.add(v);
      this.trim(keep);
      this.changed();
   }

   void trim(int keep) {
      int over = this.all.size() - Math.max(1, keep);
      if (over > 0) {
         this.all.subList(0, over).clear();
         this.changed();
      }
   }

   void remove(Violation v) {
      if (this.all.remove(v)) {
         this.changed();
      }
   }

   void clear() {
      this.all.clear();
      this.changed();
   }

   /** Call after changing a violation in place. */
   void changed() {
      this.counts.clear();
      for (Violation v : this.all) {
         if (v.status != Violation.Status.FALSE_POSITIVE) {
            this.counts.merge(v.player.toLowerCase(Locale.ROOT), 1, Integer::sum);
         }
      }

      this.dirty = true;
      this.changedAt = System.currentTimeMillis();
      this.version++;
   }

   /** Bumped on every change, so the page knows when to rebuild its filtered list. */
   int version() {
      return this.version;
   }

   /** Violations by this player across the whole history, not counting false positives. */
   int count(String player) {
      return this.counts.getOrDefault(player.toLowerCase(Locale.ROOT), 0);
   }

   /** Violations by this player logged this game session, not counting false positives. */
   int sessionCount(String player) {
      int n = 0;
      for (Violation v : this.all) {
         if (v.session && v.status != Violation.Status.FALSE_POSITIVE && v.player.equalsIgnoreCase(player)) {
            n++;
         }
      }

      return n;
   }

   int unhandled() {
      int n = 0;
      for (Violation v : this.all) {
         if (v.open()) {
            n++;
         }
      }

      return n;
   }

   /** Saves when something changed at least a second ago (so a spam wave is one write). */
   void tick() {
      if (this.dirty && System.currentTimeMillis() - this.changedAt > 1000L) {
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
      root.add("violations", GSON.toJsonTree(this.all));
      try {
         Files.createDirectories(this.file.getParent());
         Path tmp = this.file.resolveSibling(this.file.getFileName() + ".tmp");
         Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
         Files.move(tmp, this.file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException e) {
         LOGGER.warn("[Venti] Could not save {}: {}", this.file, e.toString());
      }
   }

   /** Writes the log, newest first, to a text file next to the history and returns its path. */
   Path export() throws IOException {
      Path out = this.file.resolveSibling("staff-violations-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now()) + ".txt");
      StringBuilder b = new StringBuilder();
      b.append("Venti Staff Helper - violation log (").append(this.all.size()).append(" entries, newest first)\n\n");
      for (int i = this.all.size() - 1; i >= 0; i--) {
         Violation v = this.all.get(i);
         b.append(v.evidence()).append("\n    ").append(v.category.label);
         if (!v.word.isBlank()) {
            b.append(" - ").append(v.word);
         }

         if (!v.detail.isBlank() && !v.detail.equalsIgnoreCase(v.word)) {
            b.append(" (").append(v.detail).append(')');
         }

         b.append(" - ").append(v.status.label).append('\n');
      }

      Files.createDirectories(out.getParent());
      Files.writeString(out, b.toString(), StandardCharsets.UTF_8);
      return out;
   }
}
