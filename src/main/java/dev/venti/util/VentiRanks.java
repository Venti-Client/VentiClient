package dev.venti.util;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Environment(EnvType.CLIENT)
public final class VentiRanks {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final String URL = "https://raw.githubusercontent.com/Venti-Client/VentiClient/main/ranks.json";
   public static final String OWNER_UUID = "7d60b3b1-f605-403e-9d9c-d56f3981408d";

   public static final class Rank {
      public String id;
      public String label;
      public List<Integer> colors;
      public boolean bold;
      public String title;

      public Rank(String id, String label, List<Integer> colors, boolean bold, String title) {
         this.id = id;
         this.label = label;
         this.colors = new ArrayList<>(colors);
         this.bold = bold;
         this.title = title;
      }

      public Rank copy() {
         return new Rank(this.id, this.label, this.colors, this.bold, this.title);
      }

      public int colorAt(float t) {
         if (this.colors.isEmpty()) {
            return 0xFFFFFF;
         }

         if (this.colors.size() == 1) {
            return this.colors.get(0);
         }

         float pos = Math.max(0.0F, Math.min(1.0F, t)) * (this.colors.size() - 1);
         int i = Math.min((int)pos, this.colors.size() - 2);
         return mix(this.colors.get(i), this.colors.get(i + 1), pos - i);
      }
   }

   public static final class Holder {
      public String key;
      public String name;
      public String rank;

      public Holder(String key, String name, String rank) {
         this.key = key;
         this.name = name;
         this.rank = rank;
      }

      public Holder copy() {
         return new Holder(this.key, this.name, this.rank);
      }
   }

   private static volatile Map<String, Rank> ranks = new LinkedHashMap<>();
   private static volatile List<Holder> holders = new ArrayList<>();
   private static JsonObject published;
   private static boolean loading;

   static {
      apply(defaults());
   }

   private VentiRanks() {
   }

   private static JsonObject defaults() {
      JsonObject root = new JsonObject();
      JsonObject r = new JsonObject();
      r.add("owner", rankJson("OWNER", true, "Venti Client Owner", 0xFF4D6D, 0xFFB347));
      r.add("admin", rankJson("ADMIN", true, "Venti Client Admin", 0xFF5A5A, 0xFF8A65));
      r.add("dev", rankJson("DEV", true, "Venti Client Developer", 0x7A4DFF, 0xD06BFF));
      r.add("mod", rankJson("MOD", true, "Venti Client Moderator", 0x4FD1C5, 0x6BD8FF));
      r.add("partner", rankJson("PARTNER", true, "Venti Client Partner", 0xFF6BD8, 0xB46BFF));
      r.add("vip", rankJson("VIP", true, "Venti Client VIP", 0x6EE7A0, 0xC6F68D));
      root.add("ranks", r);
      JsonObject p = new JsonObject();
      JsonObject owner = new JsonObject();
      owner.addProperty("rank", "owner");
      owner.addProperty("name", "HomeAlabama");
      p.add(OWNER_UUID, owner);
      root.add("players", p);
      return root;
   }

   private static JsonObject rankJson(String label, boolean bold, String title, int... colors) {
      JsonObject o = new JsonObject();
      o.addProperty("label", label);
      JsonArray list = new JsonArray();
      for (int c : colors) {
         list.add(hex(c));
      }

      o.add("colors", list);
      o.addProperty("bold", bold);
      o.addProperty("title", title);
      return o;
   }

   public static void load() {
      if (loading) {
         return;
      }

      loading = true;
      JsonObject local = readLocal();
      if (local != null) {
         apply(local);
      }

      HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
      HttpRequest request = HttpRequest.newBuilder(URI.create(URL + "?t=" + System.currentTimeMillis() / 60000L))
         .timeout(Duration.ofSeconds(8))
         .header("User-Agent", "VentiClient")
         .GET()
         .build();
      client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept(response -> {
         if (response.statusCode() == 200) {
            try {
               published = JsonParser.parseString(response.body()).getAsJsonObject();
               if (readLocal() == null) {
                  apply(published);
               }
            } catch (RuntimeException e) {
               LOGGER.warn("[Venti] Couldn't read the ranks list: {}", e.toString());
            }
         }
      }).exceptionally(error -> {
         LOGGER.info("[Venti] Ranks list not reachable, using built-in ranks ({})", error.toString());
         return null;
      });
   }

   private static Path localFile() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("ranks.json");
   }

   private static JsonObject readLocal() {
      Path file = localFile();
      if (!Files.isRegularFile(file)) {
         return null;
      }

      try {
         return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
      } catch (IOException | RuntimeException e) {
         LOGGER.warn("[Venti] Couldn't read {}: {}", file, e.toString());
         return null;
      }
   }

   public static boolean hasLocal() {
      return Files.isRegularFile(localFile());
   }

   public static void save(List<Rank> newRanks, List<Holder> newHolders) {
      JsonObject root = toJson(newRanks, newHolders);
      apply(root);
      try {
         Files.createDirectories(localFile().getParent());
         Files.writeString(localFile(), pretty(root));
      } catch (IOException e) {
         LOGGER.warn("[Venti] Couldn't save ranks: {}", e.toString());
      }
   }

   public static void dropLocal() {
      try {
         Files.deleteIfExists(localFile());
      } catch (IOException e) {
         LOGGER.warn("[Venti] Couldn't remove local ranks: {}", e.toString());
      }

      apply(published != null ? published : defaults());
   }

   public static String json(List<Rank> list, List<Holder> people) {
      return pretty(toJson(list, people));
   }

   public static String pretty(JsonObject root) {
      return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root);
   }

   public static JsonObject toJson(List<Rank> list, List<Holder> people) {
      JsonObject root = new JsonObject();
      JsonObject r = new JsonObject();
      for (Rank rank : list) {
         JsonObject o = new JsonObject();
         o.addProperty("label", rank.label);
         JsonArray colors = new JsonArray();
         for (int c : rank.colors) {
            colors.add(hex(c));
         }

         o.add("colors", colors);
         o.addProperty("bold", rank.bold);
         o.addProperty("title", rank.title);
         r.add(rank.id, o);
      }

      root.add("ranks", r);
      JsonObject p = new JsonObject();
      for (Holder h : people) {
         JsonObject o = new JsonObject();
         o.addProperty("rank", h.rank);
         if (h.name != null && !h.name.isBlank()) {
            o.addProperty("name", h.name);
         }

         p.add(h.key, o);
      }

      root.add("players", p);
      return root;
   }

   private static synchronized void apply(JsonObject root) {
      ranks = readRanks(root, "Venti Client ");
      holders = readHolders(root);
   }

   public static Map<String, Rank> readRanks(JsonObject root, String titlePrefix) {
      Map<String, Rank> newRanks = new LinkedHashMap<>();
      if (root.has("ranks") && root.get("ranks").isJsonObject()) {
         for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("ranks").entrySet()) {
            if (!entry.getValue().isJsonObject()) {
               continue;
            }

            JsonObject r = entry.getValue().getAsJsonObject();
            String id = entry.getKey().toLowerCase(Locale.ROOT);
            String label = r.has("label") ? r.get("label").getAsString() : id.toUpperCase(Locale.ROOT);
            List<Integer> colors = new ArrayList<>();
            if (r.has("colors") && r.get("colors").isJsonArray()) {
               for (JsonElement c : r.getAsJsonArray("colors")) {
                  colors.add(parse(c.getAsString(), 0xFFFFFF));
               }
            } else {
               colors.add(r.has("color") ? parse(r.get("color").getAsString(), 0xFFFFFF) : 0xFFFFFF);
               if (r.has("color2")) {
                  colors.add(parse(r.get("color2").getAsString(), 0xFFFFFF));
               }
            }

            boolean bold = !r.has("bold") || r.get("bold").getAsBoolean();
            String title = r.has("title") ? r.get("title").getAsString() : titlePrefix + label;
            newRanks.put(id, new Rank(id, label, colors, bold, title));
         }
      }

      return newRanks;
   }

   public static List<Holder> readHolders(JsonObject root) {
      List<Holder> newHolders = new ArrayList<>();
      if (root.has("players") && root.get("players").isJsonObject()) {
         for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("players").entrySet()) {
            String key = normalizeKey(entry.getKey());
            JsonElement v = entry.getValue();
            String rank;
            String name = null;
            if (v.isJsonObject()) {
               JsonObject o = v.getAsJsonObject();
               rank = o.has("rank") ? o.get("rank").getAsString() : "";
               name = o.has("name") ? o.get("name").getAsString() : null;
            } else {
               rank = v.getAsString();
            }

            newHolders.add(new Holder(key, name != null ? name : isUuid(key) ? null : key, rank.toLowerCase(Locale.ROOT)));
         }
      }

      return newHolders;
   }

   public static String normalizeKey(String key) {
      String k = key.strip().toLowerCase(Locale.ROOT);
      if (k.length() == 32 && k.matches("[0-9a-f]{32}")) {
         return k.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5");
      }

      return k;
   }

   public static boolean isUuid(String key) {
      return key.length() == 36 && key.charAt(8) == '-';
   }

   public static List<Rank> ranks() {
      List<Rank> out = new ArrayList<>();
      for (Rank r : ranks.values()) {
         out.add(r.copy());
      }

      return out;
   }

   public static List<Holder> holders() {
      List<Holder> out = new ArrayList<>();
      for (Holder h : holders) {
         out.add(h.copy());
      }

      return out;
   }

   public static Rank of(UUID uuid, String name) {
      if (uuid == null && name != null) {
         uuid = onlineUuid(name);
      }

      String id = null;
      String uuidKey = uuid == null ? null : uuid.toString();
      String nameKey = name == null ? null : name.strip().toLowerCase(Locale.ROOT);
      for (Holder h : holders) {
         if (uuidKey != null && h.key.equals(uuidKey)) {
            id = h.rank;
            break;
         }
      }

      if (id == null && nameKey != null) {
         boolean trustName = uuid == null || uuid.version() != 4;
         for (Holder h : holders) {
            if (!isUuid(h.key) ? h.key.equals(nameKey) : trustName && h.name != null && h.name.equalsIgnoreCase(nameKey)) {
               id = h.rank;
               break;
            }
         }
      }

      return id == null ? null : ranks.get(id);
   }

   public static Holder holder(String who) {
      String key = normalizeKey(who);
      for (Holder h : holders) {
         if (h.key.equals(key) || h.name != null && h.name.equalsIgnoreCase(key)) {
            return h.copy();
         }
      }

      return null;
   }

   public static Rank rank(String id) {
      Rank r = id == null ? null : ranks.get(id.toLowerCase(Locale.ROOT));
      return r == null ? null : r.copy();
   }

   public static List<String> holderNames() {
      List<String> out = new ArrayList<>();
      for (Holder h : holders) {
         if (h.name != null) {
            out.add(h.name);
         }
      }

      return out;
   }

   public static Rank of(String name) {
      return of(null, name);
   }

   public static boolean isOwner() {
      Minecraft mc = Minecraft.getInstance();
      UUID self = mc.player != null ? mc.player.getUUID() : mc.getUser() != null ? mc.getUser().getProfileId() : null;
      return self != null && OWNER_UUID.equals(self.toString());
   }

   private static UUID onlineUuid(String name) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() == null) {
         return null;
      }

      PlayerInfo info = mc.getConnection().getPlayerInfo(name);
      return info == null ? null : info.getProfile().id();
   }

   public static CompletableFuture<String[]> lookup(String name) {
      UUID online = onlineUuid(name);
      if (online != null) {
         PlayerInfo info = Minecraft.getInstance().getConnection().getPlayerInfo(name);
         return CompletableFuture.completedFuture(new String[]{online.toString(), info.getProfile().name()});
      }

      HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
      HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.mojang.com/users/profiles/minecraft/" + URLEncoder.encode(name, StandardCharsets.UTF_8)))
         .timeout(Duration.ofSeconds(8))
         .header("User-Agent", "VentiClient")
         .GET()
         .build();
      return client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(response -> {
         if (response.statusCode() != 200) {
            return null;
         }

         JsonObject o = JsonParser.parseString(response.body()).getAsJsonObject();
         return new String[]{normalizeKey(o.get("id").getAsString()), o.get("name").getAsString()};
      }).exceptionally(error -> null);
   }

   public static MutableComponent tag(Rank rank) {
      MutableComponent out = Component.empty();
      String label = rank.label;
      int n = label.length();
      Style hover = Style.EMPTY.withHoverEvent(new HoverEvent.ShowText(Component.literal(rank.title)));
      for (int i = 0; i < n; i++) {
         float t = n < 2 ? 0.0F : i / (float)(n - 1);
         out.append(Component.literal(String.valueOf(label.charAt(i))).withStyle(hover.withBold(rank.bold).withColor(TextColor.fromRgb(rank.colorAt(t)))));
      }

      return out.append(Component.literal(" ").withStyle(hover));
   }

   public static String hex(int rgb) {
      return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
   }

   public static int parse(String hex, int fallback) {
      String h = hex.strip().replace("#", "");
      try {
         return Integer.parseInt(h.length() > 6 ? h.substring(h.length() - 6) : h, 16);
      } catch (NumberFormatException e) {
         return fallback;
      }
   }

   private static int mix(int a, int b, float t) {
      int r = Math.round((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
      int g = Math.round((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
      int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
      return r << 16 | g << 8 | bl;
   }
}
