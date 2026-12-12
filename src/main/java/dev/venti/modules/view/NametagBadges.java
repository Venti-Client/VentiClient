package dev.venti.modules.view;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Environment(EnvType.CLIENT)
public final class NametagBadges {
   public static final String LEFT = "Left of name";
   public static final String RIGHT = "Right of name";
   public static final String ABOVE = "Above name";
   public static final String[] POSITIONS = {LEFT, RIGHT, ABOVE};
   public static final String NONE = "None";
   public static final String OUTLINE = "Outline";
   public static final String GLOW = "Glow";
   public static final String[] EFFECTS = {NONE, OUTLINE, GLOW};
   public static final float MIN_SIZE = 4.0F;
   public static final float MAX_SIZE = 40.0F;
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final List<Badge> BADGES = new ArrayList<>();
   private static final List<Holder> HOLDERS = new ArrayList<>();
   private static final Map<String, Badge> BY_PLAYER = new HashMap<>();
   private static boolean loaded;

   private NametagBadges() {
   }

   public static final class Badge {
      public String name;
      public String file = "";
      public float size = 10.0F;
      public String position = LEFT;
      public String effect = NONE;
      public int color = 0xFFFFD54A;

      Badge(String name) {
         this.name = name;
      }

      String artKey() {
         return this.file + "|" + this.effect + "|" + (NONE.equals(this.effect) ? 0 : this.color);
      }
   }

   public static final class Holder {
      public String name;
      public String badge;

      Holder(String name, String badge) {
         this.name = name;
         this.badge = badge;
      }
   }

   private static Path file() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("nametag-badges.json");
   }

   public static List<Badge> badges() {
      ensureLoaded();
      return BADGES;
   }

   public static List<Holder> holders() {
      ensureLoaded();
      return HOLDERS;
   }

   public static Badge badge(String name) {
      ensureLoaded();
      if (name == null) {
         return null;
      }

      String wanted = name.strip();
      for (Badge badge : BADGES) {
         if (badge.name.equalsIgnoreCase(wanted)) {
            return badge;
         }
      }

      return null;
   }

   public static Badge forPlayer(String name) {
      ensureLoaded();
      return name == null ? null : BY_PLAYER.get(name.toLowerCase(Locale.ROOT));
   }

   public static Holder holder(String name) {
      ensureLoaded();
      for (Holder holder : HOLDERS) {
         if (holder.name.equalsIgnoreCase(name.strip())) {
            return holder;
         }
      }

      return null;
   }

   public static int count(Badge badge) {
      int n = 0;
      for (Holder holder : holders()) {
         if (holder.badge.equalsIgnoreCase(badge.name)) {
            n++;
         }
      }

      return n;
   }

   public static Badge addBadge(String name) {
      ensureLoaded();
      String base = name == null || name.isBlank() ? "Badge" : name.strip();
      String candidate = base;
      for (int i = 2; badge(candidate) != null; i++) {
         candidate = base + " " + i;
      }

      Badge badge = new Badge(candidate);
      BADGES.add(badge);
      changed();
      return badge;
   }

   public static void removeBadge(Badge badge) {
      ensureLoaded();
      BADGES.remove(badge);
      HOLDERS.removeIf(holder -> holder.badge.equalsIgnoreCase(badge.name));
      changed();
   }

   public static boolean rename(Badge badge, String name) {
      String next = name == null ? "" : name.strip();
      if (next.isEmpty() || next.equals(badge.name)) {
         return false;
      }

      Badge other = badge(next);
      if (other != null && other != badge) {
         return false;
      }

      for (Holder holder : HOLDERS) {
         if (holder.badge.equalsIgnoreCase(badge.name)) {
            holder.badge = next;
         }
      }

      badge.name = next;
      changed();
      return true;
   }

   public static String give(String player, Badge badge) {
      ensureLoaded();
      Holder holder = holder(player);
      String result;
      if (holder == null) {
         HOLDERS.add(new Holder(player.strip(), badge.name));
         result = "Gave the " + badge.name + " badge to " + player.strip() + ".";
      } else if (holder.badge.equalsIgnoreCase(badge.name)) {
         return player.strip() + " already has the " + badge.name + " badge.";
      } else {
         holder.badge = badge.name;
         holder.name = player.strip();
         result = player.strip() + " now has the " + badge.name + " badge.";
      }

      changed();
      save();
      return result;
   }

   public static Holder remove(String player) {
      Holder holder = holder(player);
      if (holder != null) {
         HOLDERS.remove(holder);
         changed();
         save();
      }

      return holder;
   }

   public static void changed() {
      BY_PLAYER.clear();
      for (Holder holder : HOLDERS) {
         Badge badge = badge(holder.badge);
         if (badge != null) {
            BY_PLAYER.put(holder.name.toLowerCase(Locale.ROOT), badge);
         }
      }
   }

   public static void ensureLoaded() {
      if (loaded) {
         return;
      }

      loaded = true;
      Path file = file();
      if (!Files.isRegularFile(file)) {
         return;
      }

      try {
         JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
         if (root.has("badges")) {
            for (JsonElement element : root.getAsJsonArray("badges")) {
               JsonObject o = element.getAsJsonObject();
               String name = string(o, "name", "").strip();
               if (name.isEmpty() || badge(name) != null) {
                  continue;
               }

               Badge badge = new Badge(name);
               badge.file = string(o, "file", "");
               badge.size = Math.max(MIN_SIZE, Math.min(MAX_SIZE, o.has("size") ? o.get("size").getAsFloat() : 10.0F));
               badge.position = pick(string(o, "position", LEFT), POSITIONS, LEFT);
               badge.effect = pick(string(o, "effect", NONE), EFFECTS, NONE);
               badge.color = parseColor(string(o, "color", "#FFD54A"));
               BADGES.add(badge);
            }
         }

         if (root.has("players")) {
            for (JsonElement element : root.getAsJsonArray("players")) {
               JsonObject o = element.getAsJsonObject();
               String name = string(o, "name", "").strip();
               String badge = string(o, "badge", "").strip();
               if (!name.isEmpty() && badge(badge) != null && holder(name) == null) {
                  HOLDERS.add(new Holder(name, badge(badge).name));
               }
            }
         }
      } catch (IOException | RuntimeException e) {
         LOGGER.warn("[Venti] Couldn't read {}: {}", file, e.toString());
      }

      changed();
   }

   public static void save() {
      ensureLoaded();
      JsonObject root = new JsonObject();
      JsonArray badges = new JsonArray();
      for (Badge badge : BADGES) {
         JsonObject o = new JsonObject();
         o.addProperty("name", badge.name);
         o.addProperty("file", badge.file);
         o.addProperty("size", badge.size);
         o.addProperty("position", badge.position);
         o.addProperty("effect", badge.effect);
         o.addProperty("color", String.format(Locale.ROOT, "#%06X", badge.color & 0xFFFFFF));
         badges.add(o);
      }

      JsonArray players = new JsonArray();
      for (Holder holder : HOLDERS) {
         JsonObject o = new JsonObject();
         o.addProperty("name", holder.name);
         o.addProperty("badge", holder.badge);
         players.add(o);
      }

      root.add("badges", badges);
      root.add("players", players);
      try {
         Files.createDirectories(file().getParent());
         Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(root));
      } catch (IOException e) {
         LOGGER.warn("[Venti] Couldn't save nametag badges: {}", e.toString());
      }
   }

   private static String string(JsonObject o, String key, String fallback) {
      return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : fallback;
   }

   private static String pick(String value, String[] options, String fallback) {
      for (String option : options) {
         if (option.equalsIgnoreCase(value)) {
            return option;
         }
      }

      return fallback;
   }

   private static int parseColor(String text) {
      try {
         String hex = text.startsWith("#") ? text.substring(1) : text;
         return 0xFF000000 | Integer.parseInt(hex, 16) & 0xFFFFFF;
      } catch (RuntimeException e) {
         return 0xFFFFD54A;
      }
   }
}
