package dev.venti.modules.party;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.venti.modules.friends.Friends;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The saved party (config/venti/party.json): player names, matched without case. Party chat goes to the members that
 * are in the tab list at the time. Local only; nobody is told they were added.
 */
public final class Party {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final List<String> LIST = new ArrayList<>();
   private static boolean loaded;

   private Party() {
   }

   /** Every member, in the order they were added. */
   public static List<String> names() {
      ensureLoaded();
      return new ArrayList<>(LIST);
   }

   public static int size() {
      ensureLoaded();
      return LIST.size();
   }

   /** The stored spelling of this member (any case), or null. */
   public static String find(String name) {
      ensureLoaded();
      for (String each : LIST) {
         if (each.equalsIgnoreCase(name)) {
            return each;
         }
      }

      return null;
   }

   public static boolean isMember(String name) {
      return name != null && find(name) != null;
   }

   /** Adds a member, spelled as in the tab list when online. Returns the stored name, or null when already there. */
   public static String add(String typed) {
      ensureLoaded();
      if (find(typed) != null) {
         return null;
      }

      String name = typed;
      for (String online : Friends.onlineNames()) {
         if (online.equalsIgnoreCase(typed)) {
            name = online;
            break;
         }
      }

      LIST.add(name);
      save();
      return name;
   }

   /** Removes a member (any case); returns the removed name or null. */
   public static String remove(String name) {
      String found = find(name);
      if (found != null) {
         LIST.remove(found);
         save();
      }

      return found;
   }

   public static int clear() {
      ensureLoaded();
      int n = LIST.size();
      LIST.clear();
      save();
      return n;
   }

   /** Whether this member is in the tab list right now. */
   public static boolean isOnline(String name) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection == null) {
         return false;
      }

      for (PlayerInfo info : connection.getOnlinePlayers()) {
         if (info.getProfile().name().equalsIgnoreCase(name)) {
            return true;
         }
      }

      return false;
   }

   /** Updates stored spellings from the tab list ("steve" becomes "Steve" once seen). */
   static void respell() {
      ensureLoaded();
      if (LIST.isEmpty()) {
         return;
      }

      boolean changed = false;
      List<String> online = Friends.onlineNames();
      for (int i = 0; i < LIST.size(); i++) {
         for (String name : online) {
            if (name.equalsIgnoreCase(LIST.get(i)) && !name.equals(LIST.get(i))) {
               LIST.set(i, name);
               changed = true;
            }
         }
      }

      if (changed) {
         save();
      }
   }

   private static Path file() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("party.json");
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
         JsonArray array = root.isJsonObject() ? root.getAsJsonObject().getAsJsonArray("party") : root.getAsJsonArray();
         if (array == null) {
            return;
         }

         for (JsonElement el : array) {
            String name = el.isJsonObject() ? (el.getAsJsonObject().has("name") ? el.getAsJsonObject().get("name").getAsString() : null) : el.getAsString();
            if (name != null && Friends.validName(name.strip()) && find(name.strip()) == null) {
               LIST.add(name.strip());
            }
         }
      } catch (IOException | RuntimeException e) {
         LOGGER.warn("[Venti] Could not read party.json: {}", e.toString());
      }
   }

   private static void save() {
      JsonArray array = new JsonArray();
      LIST.forEach(array::add);
      JsonObject root = new JsonObject();
      root.add("party", array);
      try {
         Path file = file();
         Files.createDirectories(file.getParent());
         Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
      } catch (IOException e) {
         LOGGER.warn("[Venti] Could not save party.json: {}", e.toString());
      }
   }
}
