package dev.venti.modules.rivals;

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
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Head-to-head totals per opponent, saved to config/venti/rivals.json. Only totals are kept (no fight log): per
 * opponent its uuid, last seen name, kills, deaths, first and last fight, and the same kills/deaths per server.
 * Written compactly, atomically and debounced, so the file stays small even with thousands of opponents.
 */
@Environment(EnvType.CLIENT)
final class RivalStore {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
   private static final long SAVE_DELAY_MS = 1500L;

   /** One opponent. Totals are the sum over servers. */
   static final class Rival {
      final String key;
      UUID uuid;
      String name;
      int kills;
      int deaths;
      long first;
      long last;
      /** Server address -> {your kills, their kills}. */
      final Map<String, int[]> servers = new LinkedHashMap<>();

      Rival(String key) {
         this.key = key;
      }

      int fights() {
         return this.kills + this.deaths;
      }

      double kd() {
         return this.deaths == 0 ? this.kills : (double)this.kills / this.deaths;
      }

      int[] on(String server) {
         int[] record = this.servers.get(server);
         return record != null ? record : new int[2];
      }
   }

   private final Map<String, Rival> rivals = new HashMap<>();
   private boolean loaded;
   private boolean dirty;
   private long dirtySince;
   private int version;

   static String keyOf(UUID uuid, String name) {
      return uuid != null ? uuid.toString() : "name:" + (name == null ? "?" : name.toLowerCase(Locale.ROOT));
   }

   Collection<Rival> all() {
      this.load();
      return this.rivals.values();
   }

   Rival get(UUID uuid, String name) {
      this.load();
      Rival rival = uuid != null ? this.rivals.get(keyOf(uuid, null)) : null;
      return rival != null ? rival : this.rivals.get(keyOf(null, name));
   }

   /** Changes whenever the data does, so pages can cache sorted lists. */
   int version() {
      return this.version;
   }

   /** Adds one fight result: you killed them ({@code yourKill}) or they killed you. */
   Rival record(UUID uuid, String name, String server, boolean yourKill) {
      this.load();
      String key = keyOf(uuid, name);
      Rival rival = this.rivals.get(key);
      if (rival == null && uuid != null) {
         // Known by name only so far (a death message without a tab entry): adopt that record.
         rival = this.rivals.remove(keyOf(null, name));
         if (rival != null) {
            Rival moved = new Rival(key);
            moved.kills = rival.kills;
            moved.deaths = rival.deaths;
            moved.first = rival.first;
            moved.last = rival.last;
            moved.servers.putAll(rival.servers);
            rival = moved;
            this.rivals.put(key, rival);
         }
      }

      if (rival == null) {
         rival = new Rival(key);
         this.rivals.put(key, rival);
      }

      long now = System.currentTimeMillis();
      rival.uuid = uuid != null ? uuid : rival.uuid;
      if (name != null && !name.isBlank()) {
         rival.name = name;
      }

      if (rival.first == 0L) {
         rival.first = now;
      }

      rival.last = now;
      int[] onServer = rival.servers.computeIfAbsent(server, s -> new int[2]);
      if (yourKill) {
         rival.kills++;
         onServer[0]++;
      } else {
         rival.deaths++;
         onServer[1]++;
      }

      this.changed();
      return rival;
   }

   void remove(String key) {
      this.load();
      if (this.rivals.remove(key) != null) {
         this.changed();
      }
   }

   void clear() {
      this.load();
      this.rivals.clear();
      this.changed();
   }

   /** Forgets opponents not fought in {@code days} days; 0 keeps everyone. */
   void forgetOlderThan(int days) {
      if (days <= 0) {
         return;
      }

      this.load();
      long cutoff = System.currentTimeMillis() - days * 86_400_000L;
      if (this.rivals.values().removeIf(r -> r.last < cutoff)) {
         this.changed();
      }
   }

   private void changed() {
      this.version++;
      if (!this.dirty) {
         this.dirtySince = System.currentTimeMillis();
      }

      this.dirty = true;
   }

   /** Called every client tick: writes pending changes once they pause for a moment. */
   void tick() {
      if (this.dirty && System.currentTimeMillis() - this.dirtySince >= SAVE_DELAY_MS) {
         this.saveNow();
      }
   }

   static Path file() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("rivals.json");
   }

   void load() {
      if (this.loaded) {
         return;
      }

      this.loaded = true;
      Path file = file();
      if (!Files.isRegularFile(file)) {
         return;
      }

      try {
         JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
         JsonArray list = root.isJsonObject() && root.getAsJsonObject().has("players") ? root.getAsJsonObject().getAsJsonArray("players") : new JsonArray();
         for (JsonElement e : list) {
            if (!e.isJsonObject()) {
               continue;
            }

            JsonObject o = e.getAsJsonObject();
            UUID uuid = null;
            if (o.has("u")) {
               try {
                  uuid = UUID.fromString(o.get("u").getAsString());
               } catch (IllegalArgumentException ignored) {
               }
            }

            String name = o.has("n") ? o.get("n").getAsString() : null;
            Rival rival = new Rival(keyOf(uuid, name));
            rival.uuid = uuid;
            rival.name = name;
            rival.first = o.has("f") ? o.get("f").getAsLong() : 0L;
            rival.last = o.has("l") ? o.get("l").getAsLong() : 0L;
            if (o.has("s") && o.get("s").isJsonObject()) {
               for (Map.Entry<String, JsonElement> server : o.getAsJsonObject("s").entrySet()) {
                  JsonArray kd = server.getValue().getAsJsonArray();
                  int[] record = {kd.get(0).getAsInt(), kd.get(1).getAsInt()};
                  rival.servers.put(server.getKey(), record);
                  rival.kills += record[0];
                  rival.deaths += record[1];
               }
            }

            this.rivals.put(rival.key, rival);
         }

         LOGGER.info("[Venti] Rivals: loaded {} opponents", this.rivals.size());
      } catch (IOException | RuntimeException e) {
         LOGGER.error("[Venti] Rivals: could not read {}", file, e);
      }
   }

   void saveNow() {
      if (!this.dirty) {
         return;
      }

      this.dirty = false;
      JsonObject root = new JsonObject();
      root.addProperty("version", 1);
      JsonArray list = new JsonArray();
      List<Rival> sorted = new ArrayList<>(this.rivals.values());
      sorted.sort((a, b) -> Long.compare(b.last, a.last));
      for (Rival rival : sorted) {
         JsonObject o = new JsonObject();
         if (rival.uuid != null) {
            o.addProperty("u", rival.uuid.toString());
         }

         if (rival.name != null) {
            o.addProperty("n", rival.name);
         }

         o.addProperty("f", rival.first);
         o.addProperty("l", rival.last);
         JsonObject servers = new JsonObject();
         rival.servers.forEach((server, record) -> {
            JsonArray kd = new JsonArray();
            kd.add(record[0]);
            kd.add(record[1]);
            servers.add(server, kd);
         });
         o.add("s", servers);
         list.add(o);
      }

      root.add("players", list);
      Path file = file();
      try {
         Files.createDirectories(file.getParent());
         Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
         Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
         try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (IOException atomicFailed) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (IOException | RuntimeException e) {
         LOGGER.error("[Venti] Rivals: could not save {}", file, e);
      }
   }
}
