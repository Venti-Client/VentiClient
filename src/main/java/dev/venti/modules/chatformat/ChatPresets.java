package dev.venti.modules.chatformat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.venti.config.ColorSetting;
import dev.venti.config.Setting;
import dev.venti.config.Settings;
import dev.venti.module.Module;
import dev.venti.module.Modules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ChatPresets {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   public static final List<String> KEYS = List.of(
      "commands.prefix-text",
      "commands.prefix-style",
      "commands.prefix-color",
      "commands.gradient-end",
      "commands.brackets",
      "commands.bracket-color",
      "commands.bold",
      "commands.font",
      "commands.font-scope",
      "commands.message-color",
      "party.party-color",
      "party.whisper-color-mode",
      "party.whisper-color",
      "chat-format.layout",
      "chat-format.icon",
      "chat-format.arrow",
      "chat-format.separator",
      "chat-format.wrap",
      "chat-format.party-label",
      "chat-format.party-bold",
      "chat-format.names",
      "chat-format.rank-tags",
      "chat-format.toggle-style",
      "chat-format.text-color",
      "chat-format.muted-color",
      "chat-format.italic"
   );
   private static final List<Preset> BUILTIN = new ArrayList<>();
   private static List<Preset> user = new ArrayList<>();
   private static long scannedAt;

   public record Preset(String name, boolean builtin, JsonObject values, String file) {
   }

   static {
      builtin("Venti");
      builtin("Minimal",
         "commands.prefix-text", "Venti", "commands.prefix-style", "Solid", "commands.prefix-color", "#AEB6D6", "commands.brackets", "Arrow »",
         "commands.bracket-color", "#5C6078", "commands.bold", "false", "commands.message-color", "#D3D6E2",
         "party.whisper-color-mode", "Custom", "party.whisper-color", "#9AA4C7", "party.party-color", "#9FC9B8",
         "chat-format.layout", "Compact", "chat-format.icon", "None", "chat-format.arrow", "»", "chat-format.party-label", "Party",
         "chat-format.party-bold", "false", "chat-format.names", "White", "chat-format.rank-tags", "Muted", "chat-format.toggle-style", "Name: Enabled",
         "chat-format.text-color", "#D3D6E2", "chat-format.muted-color", "#6E7287");
      builtin("Neon",
         "commands.prefix-text", "VENTI", "commands.prefix-color", "#FF2BD6", "commands.gradient-end", "#00F0FF", "commands.brackets", "< >",
         "commands.bracket-color", "#7A3CFF", "commands.font", "Rajdhani", "commands.message-color", "#E8FCFF",
         "party.whisper-color-mode", "Custom", "party.whisper-color", "#00F0FF", "party.party-color", "#FF2BD6",
         "chat-format.icon", "✦", "chat-format.arrow", "➜", "chat-format.separator", "»", "chat-format.names", "Accent",
         "chat-format.party-label", "✦ PARTY", "chat-format.toggle-style", "✔ Name", "chat-format.text-color", "#E8FCFF", "chat-format.muted-color", "#7D6BA8");
      builtin("Pastel",
         "commands.prefix-color", "#FFB3C7", "commands.gradient-end", "#B5D8FF", "commands.brackets", "( )", "commands.bracket-color", "#C9B8D9",
         "commands.bold", "false", "commands.font", "Manrope", "commands.message-color", "#F3EAF7",
         "party.whisper-color-mode", "Custom", "party.whisper-color", "#C3A6FF", "party.party-color", "#9EE6CF",
         "chat-format.icon", "❀", "chat-format.party-label", "❀ Party", "chat-format.party-bold", "false", "chat-format.toggle-style", "Name » on",
         "chat-format.text-color", "#F3EAF7", "chat-format.muted-color", "#A99BB8");
      builtin("Mono",
         "commands.prefix-text", "VENTI", "commands.prefix-style", "Solid", "commands.prefix-color", "#FFFFFF", "commands.bracket-color", "#6B6B6B",
         "commands.font", "Silkscreen", "commands.message-color", "#D6D6D6",
         "party.whisper-color-mode", "Custom", "party.whisper-color", "#BDBDBD", "party.party-color", "#FFFFFF",
         "chat-format.icon", "▸", "chat-format.arrow", "▸", "chat-format.names", "White", "chat-format.rank-tags", "Muted",
         "chat-format.party-label", "PARTY", "chat-format.toggle-style", "Name [ON]", "chat-format.text-color", "#D6D6D6", "chat-format.muted-color", "#7A7A7A");
      builtin("Compact",
         "commands.prefix-text", "V", "commands.brackets", "Arrow »",
         "chat-format.layout", "Compact", "chat-format.party-label", "P", "chat-format.toggle-style", "✔ Name");
      builtin("Bubble",
         "commands.prefix-text", "venti", "commands.prefix-color", "#7CC6FF", "commands.gradient-end", "#C6A8FF", "commands.brackets", "( )",
         "commands.bracket-color", "#7F8BB0", "commands.font", "Manrope", "commands.message-color", "#EAF2FF",
         "party.whisper-color-mode", "Custom", "party.whisper-color", "#7CC6FF", "party.party-color", "#FFC870",
         "chat-format.icon", "●", "chat-format.wrap", "( )", "chat-format.party-label", "● party", "chat-format.toggle-style", "Name » on",
         "chat-format.text-color", "#EAF2FF", "chat-format.muted-color", "#8C97B8");
      builtin("Classic MC",
         "commands.prefix-text", "Venti", "commands.prefix-style", "Solid", "commands.prefix-color", "#FFAA00", "commands.bracket-color", "#AAAAAA",
         "commands.bold", "false", "commands.font", "Minecraft", "commands.message-color", "#FFFFFF",
         "party.whisper-color-mode", "Custom", "party.whisper-color", "#AAAAAA", "party.party-color", "#5555FF",
         "chat-format.layout", "Classic", "chat-format.party-label", "[Party]", "chat-format.party-bold", "false", "chat-format.names", "Accent",
         "chat-format.rank-tags", "Solid", "chat-format.toggle-style", "Name: Enabled", "chat-format.text-color", "#FFFFFF", "chat-format.muted-color", "#AAAAAA");
      builtin("Sunset",
         "commands.prefix-color", "#FF7A59", "commands.gradient-end", "#FFC46B", "commands.brackets", "« »", "commands.bracket-color", "#8A5A6B",
         "commands.message-color", "#FFEDE0",
         "party.whisper-color-mode", "Custom", "party.whisper-color", "#FF9A6B", "party.party-color", "#FFD36B",
         "chat-format.icon", "➤", "chat-format.arrow", "➜", "chat-format.separator", "▸", "chat-format.party-label", "☀ Party",
         "chat-format.toggle-style", "Name » on", "chat-format.text-color", "#FFEDE0", "chat-format.muted-color", "#A88C86");
      builtin("Matrix",
         "commands.prefix-text", "VENTI", "commands.prefix-style", "Solid", "commands.prefix-color", "#39FF7A", "commands.bracket-color", "#1E6B3A",
         "commands.bold", "false", "commands.font", "Jersey 10", "commands.message-color", "#B8FFCF",
         "party.whisper-color-mode", "Custom", "party.whisper-color", "#39FF7A", "party.party-color", "#9BFF5C",
         "chat-format.icon", "▸", "chat-format.arrow", "»", "chat-format.separator", "»", "chat-format.names", "Accent", "chat-format.rank-tags", "Solid",
         "chat-format.party-label", "[PARTY]", "chat-format.toggle-style", "Name [ON]", "chat-format.text-color", "#B8FFCF", "chat-format.muted-color", "#3F8F5A");
   }

   private ChatPresets() {
   }

   private static void builtin(String name, String... pairs) {
      JsonObject values = new JsonObject();
      for (int i = 0; i + 1 < pairs.length; i += 2) {
         values.addProperty(pairs[i], pairs[i + 1]);
      }

      BUILTIN.add(new Preset(name, true, values, null));
   }

   public static Path dir() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("chat-formats");
   }

   public static List<Preset> builtins() {
      return BUILTIN;
   }

   public static List<Preset> user() {
      return user;
   }

   public static List<Preset> all() {
      List<Preset> out = new ArrayList<>(BUILTIN);
      out.addAll(user);
      return out;
   }

   public static List<String> names() {
      return all().stream().map(Preset::name).toList();
   }

   public static List<String> freshNames() {
      long now = System.currentTimeMillis();
      if (now - scannedAt > 2000L) {
         scan();
      }

      return names();
   }

   public static Preset current() {
      JsonObject now = capture();
      for (Preset preset : user) {
         if (matches(preset, now)) {
            return preset;
         }
      }

      for (Preset preset : BUILTIN) {
         if (matches(preset, now)) {
            return preset;
         }
      }

      return null;
   }

   public static Preset find(String typed) {
      if (typed == null) {
         return null;
      }

      String want = typed.strip();
      for (Preset preset : user) {
         if (preset.name.equalsIgnoreCase(want)) {
            return preset;
         }
      }

      for (Preset preset : BUILTIN) {
         if (preset.name.equalsIgnoreCase(want)) {
            return preset;
         }
      }

      String squashed = squash(want);
      for (Preset preset : all()) {
         if (squash(preset.name).equals(squashed)) {
            return preset;
         }
      }

      return null;
   }

   private static String squash(String text) {
      return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
   }

   public static void scan() {
      scannedAt = System.currentTimeMillis();
      List<Preset> found = new ArrayList<>();
      Path dir = dir();
      if (Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
         try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json") && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).toList()) {
               try {
                  JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
                  String fileName = file.getFileName().toString();
                  String name = root.has("name") ? root.get("name").getAsString().strip() : fileName.substring(0, fileName.length() - 5);
                  JsonObject values = root.has("settings") ? root.getAsJsonObject("settings") : new JsonObject();
                  if (!name.isEmpty()) {
                     found.add(new Preset(name, false, values, fileName));
                  }
               } catch (IOException | RuntimeException e) {
                  LOGGER.warn("[Venti] Chat Format: skipping preset {}: {}", file.getFileName(), e.toString());
               }
            }
         } catch (IOException ignored) {
         }
      }

      found.sort(Comparator.comparing(Preset::name, String.CASE_INSENSITIVE_ORDER));
      user = found;
   }

   private static Setting<?> setting(String key) {
      int dot = key.indexOf('.');
      if (dot <= 0) {
         return null;
      }

      String id = key.substring(0, dot);
      String name = key.substring(dot + 1);
      for (Module module : Modules.all()) {
         if (module.id().equals(id)) {
            for (Setting<?> setting : module.settings().all()) {
               if (name.equals(setting.key())) {
                  return setting;
               }
            }
         }
      }

      return null;
   }

   private static JsonElement normalize(Setting<?> setting, JsonElement value) {
      if (setting instanceof ColorSetting && value.isJsonPrimitive()) {
         String hex = value.getAsString().strip().replace("#", "");
         if (hex.length() == 6) {
            return new JsonPrimitive("#FF" + hex.toUpperCase(Locale.ROOT));
         }
      }

      return value;
   }

   public static JsonObject capture() {
      JsonObject out = new JsonObject();
      for (String key : KEYS) {
         Setting<?> setting = setting(key);
         if (setting != null) {
            out.add(key, Settings.json(setting));
         }
      }

      return out;
   }

   public static JsonObject resolve(Preset preset) {
      JsonObject out = new JsonObject();
      for (String key : KEYS) {
         Setting<?> setting = setting(key);
         if (setting != null) {
            JsonElement value = preset.values.get(key);
            out.add(key, value != null ? normalize(setting, value) : Settings.defaultJson(setting));
         }
      }

      return out;
   }

   public static boolean matches(Preset preset, JsonObject current) {
      JsonObject resolved = resolve(preset);
      for (String key : resolved.keySet()) {
         JsonElement now = current.get(key);
         if (now == null || !now.getAsString().equalsIgnoreCase(resolved.get(key).getAsString())) {
            return false;
         }
      }

      return true;
   }

   public static int apply(Preset preset) {
      Set<Module> touched = new HashSet<>();
      int applied = 0;
      for (String key : KEYS) {
         Setting<?> setting = setting(key);
         if (setting == null) {
            continue;
         }

         JsonElement value = preset.values.get(key);
         if (value == null) {
            setting.reset();
         } else if (Settings.apply(setting, normalize(setting, value))) {
            applied++;
         }

         touched.add(owner(key));
      }

      for (Module module : touched) {
         if (module != null) {
            module.settings().save();
         }
      }

      return applied;
   }

   private static Module owner(String key) {
      String id = key.substring(0, key.indexOf('.'));
      for (Module module : Modules.all()) {
         if (module.id().equals(id)) {
            return module;
         }
      }

      return null;
   }

   public static String fileName(String name) {
      String clean = name.replaceAll("[^A-Za-z0-9 _-]", "").strip().replace(' ', '-').toLowerCase(Locale.ROOT);
      if (clean.length() > 40) {
         clean = clean.substring(0, 40);
      }

      return clean.isEmpty() ? null : clean + ".json";
   }

   public static String cleanName(String typed) {
      String name = typed == null ? "" : typed.replaceAll("[\\p{Cntrl}\"]", "").strip();
      return name.length() > 32 ? name.substring(0, 32).strip() : name;
   }

   private static String write(String name, JsonObject values, String replacing) throws IOException {
      String file = fileName(name);
      if (file == null) {
         throw new IOException("use letters or numbers in the name");
      }

      Path dir = dir();
      Files.createDirectories(dir);
      JsonObject root = new JsonObject();
      root.addProperty("name", name);
      root.addProperty("format", 1);
      root.add("settings", values);
      Path target = dir.resolve(file);
      Path temp = dir.resolve(file + ".tmp");
      Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
      Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
      if (replacing != null && !replacing.equals(file)) {
         Files.deleteIfExists(dir.resolve(replacing));
      }

      scan();
      return file;
   }

   public static String saveCurrent(String typed) {
      String name = cleanName(typed);
      if (name.isEmpty() || fileName(name) == null) {
         return "Type a name first.";
      }

      for (Preset preset : BUILTIN) {
         if (preset.name.equalsIgnoreCase(name)) {
            return "\"" + preset.name + "\" is a built-in preset. Pick another name.";
         }
      }

      try {
         Preset old = find(name);
         write(name, capture(), old != null && !old.builtin ? old.file : null);
         return null;
      } catch (IOException e) {
         return "Could not save: " + e.getMessage();
      }
   }

   public static String rename(Preset preset, String typed) {
      String name = cleanName(typed);
      if (preset.builtin) {
         return "Built-in presets can't be renamed.";
      }

      if (name.isEmpty() || fileName(name) == null) {
         return "Type the new name first.";
      }

      Preset other = find(name);
      if (other != null && other != preset && (other.builtin || !other.file.equals(preset.file))) {
         return "A preset called \"" + other.name + "\" already exists.";
      }

      try {
         write(name, preset.values, preset.file);
         return null;
      } catch (IOException e) {
         return "Could not rename: " + e.getMessage();
      }
   }

   public static String delete(Preset preset) {
      if (preset.builtin) {
         return "Built-in presets can't be deleted.";
      }

      try {
         Files.deleteIfExists(dir().resolve(preset.file));
         scan();
         return null;
      } catch (IOException e) {
         return "Could not delete: " + e.getMessage();
      }
   }

   public static String export(Preset preset) {
      String name = preset.builtin ? preset.name + " copy" : preset.name;
      Preset existing = find(name);
      try {
         String file = write(name, preset.builtin ? resolve(preset) : preset.values, existing != null && !existing.builtin ? existing.file : preset.file);
         return "chat-formats/" + file;
      } catch (IOException e) {
         return null;
      }
   }

   public static String json(Preset preset) {
      JsonObject root = new JsonObject();
      root.addProperty("name", preset.name);
      root.addProperty("format", 1);
      root.add("settings", preset.builtin ? resolve(preset) : preset.values);
      return GSON.toJson(root);
   }

   public static String importJson(String text) {
      JsonObject root;
      try {
         root = JsonParser.parseString(text == null ? "" : text).getAsJsonObject();
      } catch (RuntimeException e) {
         return "The clipboard doesn't hold a chat format preset (JSON).";
      }

      if (!root.has("settings") || !root.get("settings").isJsonObject()) {
         return "That JSON has no \"settings\" object.";
      }

      JsonObject values = new JsonObject();
      Map<String, JsonElement> kept = new LinkedHashMap<>();
      for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("settings").entrySet()) {
         if (KEYS.contains(entry.getKey()) && entry.getValue().isJsonPrimitive()) {
            kept.put(entry.getKey(), entry.getValue());
         }
      }

      if (kept.isEmpty()) {
         return "That preset has no chat format settings.";
      }

      kept.forEach(values::add);
      String base = cleanName(root.has("name") && root.get("name").isJsonPrimitive() ? root.get("name").getAsString() : "Imported");
      if (base.isEmpty()) {
         base = "Imported";
      }

      String name = base;
      for (int i = 2; find(name) != null; i++) {
         name = base + " " + i;
      }

      try {
         write(name, values, null);
         return null;
      } catch (IOException e) {
         return "Could not import: " + e.getMessage();
      }
   }
}
