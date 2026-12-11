package dev.venti.modules.friends;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.venti.util.VentiRanks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Environment(EnvType.CLIENT)
public final class CustomRanks {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static volatile Map<String, VentiRanks.Rank> ranks = new LinkedHashMap<>();
   private static volatile Map<String, VentiRanks.Holder> holders = new LinkedHashMap<>();
   private static boolean loaded;

   private CustomRanks() {
   }

   private static Path file() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("custom-ranks.json");
   }

   public static synchronized void ensureLoaded() {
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
         apply(new ArrayList<>(VentiRanks.readRanks(root, "").values()), VentiRanks.readHolders(root));
      } catch (IOException | RuntimeException e) {
         LOGGER.warn("[Venti] Couldn't read {}: {}", file, e.toString());
      }
   }

   private static void apply(List<VentiRanks.Rank> newRanks, List<VentiRanks.Holder> newHolders) {
      Map<String, VentiRanks.Rank> r = new LinkedHashMap<>();
      for (VentiRanks.Rank rank : newRanks) {
         r.put(rank.id, rank.copy());
      }

      Map<String, VentiRanks.Holder> h = new LinkedHashMap<>();
      for (VentiRanks.Holder holder : newHolders) {
         h.put(holder.key.toLowerCase(Locale.ROOT), holder.copy());
      }

      ranks = r;
      holders = h;
   }

   public static synchronized void save(List<VentiRanks.Rank> newRanks, List<VentiRanks.Holder> newHolders) {
      ensureLoaded();
      apply(newRanks, newHolders);
      try {
         Files.createDirectories(file().getParent());
         Files.writeString(file(), VentiRanks.pretty(VentiRanks.toJson(newRanks, newHolders)));
      } catch (IOException e) {
         LOGGER.warn("[Venti] Couldn't save custom ranks: {}", e.toString());
      }
   }

   public static List<VentiRanks.Rank> ranks() {
      ensureLoaded();
      List<VentiRanks.Rank> out = new ArrayList<>();
      for (VentiRanks.Rank r : ranks.values()) {
         out.add(r.copy());
      }

      return out;
   }

   public static List<VentiRanks.Holder> holders() {
      ensureLoaded();
      List<VentiRanks.Holder> out = new ArrayList<>();
      for (VentiRanks.Holder h : holders.values()) {
         out.add(h.copy());
      }

      return out;
   }

   public static VentiRanks.Rank of(String name) {
      if (name == null) {
         return null;
      }

      ensureLoaded();
      VentiRanks.Holder h = holders.get(name.strip().toLowerCase(Locale.ROOT));
      return h == null ? null : ranks.get(h.rank);
   }

   public static boolean any() {
      ensureLoaded();
      return !holders.isEmpty();
   }

   public static List<String> names() {
      ensureLoaded();
      List<String> out = new ArrayList<>();
      for (VentiRanks.Holder h : holders.values()) {
         out.add(h.name != null ? h.name : h.key);
      }

      return out;
   }

   public static List<String> rankIds() {
      ensureLoaded();
      return new ArrayList<>(ranks.keySet());
   }
}
