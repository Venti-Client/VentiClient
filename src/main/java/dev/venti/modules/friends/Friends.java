package dev.venti.modules.friends;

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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Friends {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final List<Entry> LIST = new ArrayList<>();
   private static boolean loaded;

   private Friends() {
   }

   public static final class Entry {
      String name;
      UUID uuid;

      Entry(String name, UUID uuid) {
         this.name = name;
         this.uuid = uuid;
      }

      public String name() {
         return this.name;
      }

      public UUID uuid() {
         return this.uuid;
      }
   }

   public static boolean isFriend(Player player) {
      if (player == null || !FriendsModule.on()) {
         return false;
      }

      ensureLoaded();
      UUID id = player.getUUID();
      String name = player.getGameProfile().name();
      for (int i = 0; i < LIST.size(); i++) {
         Entry e = LIST.get(i);
         if (e.uuid != null ? e.uuid.equals(id) : e.name.equalsIgnoreCase(name)) {
            return true;
         }
      }

      return false;
   }

   public static boolean isFriend(String name) {
      return name != null && FriendsModule.on() && find(name) != null;
   }

   public static boolean isFriendName(String name) {
      return name != null && find(name) != null;
   }

   public static List<Entry> all() {
      ensureLoaded();
      return LIST;
   }

   public static List<String> names() {
      ensureLoaded();
      List<String> out = new ArrayList<>(LIST.size());
      for (Entry e : LIST) {
         out.add(e.name);
      }

      return out;
   }

   public static Entry find(String name) {
      ensureLoaded();
      for (Entry e : LIST) {
         if (e.name.equalsIgnoreCase(name)) {
            return e;
         }
      }

      return null;
   }

   public static Entry add(String typed) {
      ensureLoaded();
      if (find(typed) != null) {
         return null;
      }

      PlayerInfo online = online(typed);
      Entry e = online != null ? new Entry(online.getProfile().name(), online.getProfile().id()) : new Entry(typed, null);
      LIST.add(e);
      save();
      return e;
   }

   public static Entry remove(String name) {
      Entry e = find(name);
      if (e != null) {
         LIST.remove(e);
         save();
      }

      return e;
   }

   public static int clear() {
      ensureLoaded();
      int n = LIST.size();
      LIST.clear();
      save();
      return n;
   }

   public static boolean validName(String name) {
      if (name == null || name.isEmpty() || name.length() > 16) {
         return false;
      }

      for (int i = 0; i < name.length(); i++) {
         char c = name.charAt(i);
         if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_')) {
            return false;
         }
      }

      return true;
   }

   public static List<String> onlineNames() {
      Minecraft mc = Minecraft.getInstance();
      ClientPacketListener connection = mc.getConnection();
      List<String> out = new ArrayList<>();
      if (connection == null) {
         return out;
      }

      UUID self = mc.player != null ? mc.player.getUUID() : null;
      for (PlayerInfo info : connection.getOnlinePlayers()) {
         if (!info.getProfile().id().equals(self)) {
            out.add(info.getProfile().name());
         }
      }

      out.sort(String.CASE_INSENSITIVE_ORDER);
      return out;
   }

   public static boolean isOnline(Entry e) {
      Minecraft mc = Minecraft.getInstance();
      ClientPacketListener connection = mc.getConnection();
      if (connection == null) {
         return false;
      }

      if (e.uuid != null) {
         return connection.getPlayerInfo(e.uuid) != null;
      }

      return online(e.name) != null;
   }

   private static PlayerInfo online(String name) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection == null) {
         return null;
      }

      for (PlayerInfo info : connection.getOnlinePlayers()) {
         if (info.getProfile().name().equalsIgnoreCase(name)) {
            return info;
         }
      }

      return null;
   }

   static void resolveFromTabList() {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection == null || LIST.isEmpty()) {
         return;
      }

      boolean changed = false;
      for (Entry e : LIST) {
         if (e.uuid != null) {
            PlayerInfo info = connection.getPlayerInfo(e.uuid);
            if (info != null && !info.getProfile().name().equals(e.name) && validName(info.getProfile().name())) {
               e.name = info.getProfile().name();
               changed = true;
            }
         } else {
            PlayerInfo info = online(e.name);
            if (info != null) {
               e.uuid = info.getProfile().id();
               e.name = info.getProfile().name();
               changed = true;
            }
         }
      }

      if (changed) {
         save();
      }
   }

   private static Path file() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("friends.json");
   }

   static void ensureLoaded() {
      if (!loaded) {
         loaded = true;
         load();
      }
   }

   private static void load() {
      LIST.clear();
      Path file = file();
      if (!Files.isRegularFile(file)) {
         return;
      }

      try {
         JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
         JsonArray array = root.isJsonObject() ? root.getAsJsonObject().getAsJsonArray("friends") : root.getAsJsonArray();
         if (array == null) {
            return;
         }

         for (JsonElement el : array) {
            String name;
            UUID uuid = null;
            if (el.isJsonObject()) {
               JsonObject o = el.getAsJsonObject();
               name = o.has("name") ? o.get("name").getAsString() : null;
               if (o.has("uuid")) {
                  try {
                     uuid = UUID.fromString(o.get("uuid").getAsString());
                  } catch (IllegalArgumentException ignored) {
                  }
               }
            } else {
               name = el.getAsString();
            }

            if (name != null && !name.isBlank() && find(name) == null) {
               LIST.add(new Entry(name.strip(), uuid));
            }
         }
      } catch (IOException | RuntimeException e) {
         LOGGER.warn("[Venti] Could not read friends.json: {}", e.toString());
      }
   }

   private static void save() {
      JsonArray array = new JsonArray();
      for (Entry e : LIST) {
         JsonObject o = new JsonObject();
         o.addProperty("name", e.name);
         if (e.uuid != null) {
            o.addProperty("uuid", e.uuid.toString());
         }

         array.add(o);
      }

      JsonObject root = new JsonObject();
      root.add("friends", array);
      try {
         Path file = file();
         Files.createDirectories(file.getParent());
         Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
      } catch (IOException e) {
         LOGGER.warn("[Venti] Could not save friends.json: {}", e.toString());
      }
   }
}
