package dev.venti.modules.totem;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import dev.venti.config.BooleanSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringSetting;
import dev.venti.gui.Theme;
import dev.venti.gui.image.PictureFrames;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

public final class CustomTotemModule extends Module {
   public static final String PACK_ID = "venti:custom_totem";
   private static final String TEXTURE = "assets/minecraft/textures/item/totem_of_undying.png";
   private static final int MAX_FRAMES = 128;
   private static final long MAX_PIXELS = 16777216L;
   private final StringSetting image = this.add("image", new StringSetting("Totem Image", "").files(Theme.IMAGE_TYPES));
   private final NumberSetting resolution = this.add("texture-size", new NumberSetting("Quality (px)", 512.0F, 64.0F, 1024.0F).step(64.0F));
   private final BooleanSetting animate = this.add("animate", new BooleanSetting("Play GIF", true));
   private int reloadIn = -1;

   public CustomTotemModule() {
      super("custom-totem", "Custom Totem", "Sets the totem of undying (and its pop animation) to any picture or animated GIF you choose.", ModuleCategory.RENDER);
      this.image.onChange(this::scheduleRebuild);
      this.resolution.onChange(this::scheduleRebuild);
      this.animate.onChange(this::scheduleRebuild);
   }

   public static Path packDir() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("totem-pack");
   }

   public static Pack profile() {
      Path dir = packDir();
      writeMeta(dir);
      PackLocationInfo info = new PackLocationInfo(PACK_ID, Component.literal("Venti Custom Totem"), PackSource.BUILT_IN, java.util.Optional.empty());
      PackSelectionConfig position = new PackSelectionConfig(true, Pack.Position.TOP, true);
      return Pack.readMetaAndCreate(info, new PathPackResources.PathResourcesSupplier(dir), PackType.CLIENT_RESOURCES, position);
   }

   public void prepare() {
      this.rebuild(false);
   }

   @Override
   protected void onEnable() {
      this.scheduleRebuild();
   }

   @Override
   protected void onDisable() {
      this.scheduleRebuild();
   }

   @Override
   protected void onTick() {
   }

   private void scheduleRebuild() {
      this.reloadIn = 10;
   }

   public void tickReload() {
      if (this.reloadIn > 0 && --this.reloadIn == 0) {
         this.reloadIn = -1;
         this.rebuild(true);
      }
   }

   private void rebuild(boolean reload) {
      Path texture = packDir().resolve(TEXTURE);
      Path animation = packDir().resolve(TEXTURE + ".mcmeta");
      try {
         Files.deleteIfExists(texture);
         Files.deleteIfExists(animation);
         if (this.isEnabled() && !this.image.get().isBlank()) {
            this.writeTexture(texture, animation);
         }
      } catch (IOException | RuntimeException e) {
         LOGGER.warn("[Venti] Custom Totem could not build its texture", e);
         this.chat(Component.literal("couldn't load " + this.image.get()).withStyle(ChatFormatting.RED));
      }

      if (reload && Minecraft.getInstance().getResourceManager() != null) {
         Minecraft.getInstance().reloadResourcePacks();
      }
   }

   private void writeTexture(Path texture, Path animation) throws IOException {
      int wanted = Math.round(this.resolution.get());
      int cap = this.animate.get() ? MAX_FRAMES : 1;
      List<PictureFrames.Frame> frames = PictureFrames.load(this.image.get(), wanted, cap + 1);
      if (frames.size() > cap) {
         frames = frames.subList(0, cap);
         if (this.animate.get()) {
            this.chat(Component.literal(this.image.get() + " has more than " + cap + " frames, only the first " + cap + " play").withStyle(ChatFormatting.GRAY));
         }
      }

      List<int[]> timing = new ArrayList<>();
      long elapsed = 0L;
      int ticks = 0;
      for (int f = 0; f < frames.size(); f++) {
         elapsed += frames.get(f).delayMs();
         int end = (int)Math.round(elapsed / 50.0);
         if (end > ticks) {
            timing.add(new int[]{f, end - ticks});
            ticks = end;
         }
      }

      if (timing.isEmpty()) {
         timing.add(new int[]{0, 1});
      }

      List<PictureFrames.Frame> used = new ArrayList<>();
      for (int[] entry : timing) {
         used.add(frames.get(entry[0]));
      }

      int limit = Math.max(16, Math.min(wanted, (int)Math.sqrt((double)MAX_PIXELS / used.size()) / 16 * 16));
      int natural = Math.max(used.get(0).width(), used.get(0).height());
      if (natural > limit) {
         if (used.size() > 1 && limit < wanted) {
            LOGGER.info("[Venti] Custom Totem plays {} ({} frames) at {} px to keep its memory use down", this.image.get(), used.size(), limit);
         }

         used = used.stream().map(frame -> PictureFrames.fit(frame, limit)).toList();
      } else {
         int factor = Math.max(1, limit / natural);
         if (factor > 1) {
            used = used.stream().map(frame -> PictureFrames.nearest(frame, frame.width() * factor, frame.height() * factor)).toList();
         }
      }

      int side = Math.max(16, (Math.max(used.get(0).width(), used.get(0).height()) + 15) / 16 * 16);
      int columns = (int)Math.ceil(Math.sqrt(used.size()));
      int rows = (used.size() + columns - 1) / columns;
      Files.createDirectories(texture.getParent());
      try (NativeImage sheet = new NativeImage(side * columns, side * rows, true)) {
         for (int f = 0; f < used.size(); f++) {
            PictureFrames.Frame frame = used.get(f);
            int left = f % columns * side + (side - frame.width()) / 2;
            int top = f / columns * side + (side - frame.height()) / 2;
            for (int y = 0; y < frame.height(); y++) {
               for (int x = 0; x < frame.width(); x++) {
                  sheet.setPixel(left + x, top + y, frame.argb()[y * frame.width() + x]);
               }
            }
         }

         sheet.writeToFile(texture);
      }

      if (used.size() > 1) {
         JsonArray order = new JsonArray();
         for (int f = 0; f < used.size(); f++) {
            JsonObject entry = new JsonObject();
            entry.addProperty("index", f);
            entry.addProperty("time", timing.get(f)[1]);
            order.add(entry);
         }

         JsonObject anim = new JsonObject();
         anim.addProperty("frametime", 1);
         anim.addProperty("width", side);
         anim.addProperty("height", side);
         anim.addProperty("interpolate", false);
         anim.add("frames", order);
         JsonObject root = new JsonObject();
         root.add("animation", anim);
         Files.writeString(animation, root.toString(), StandardCharsets.UTF_8);
      }
   }

   private static void writeMeta(Path dir) {
      try {
         Files.createDirectories(dir);
         int format = SharedConstants.RESOURCE_PACK_FORMAT_MAJOR;
         JsonObject pack = new JsonObject();
         pack.addProperty("description", "Venti custom totem");
         pack.addProperty("pack_format", format);
         pack.addProperty("min_format", format);
         pack.addProperty("max_format", format);
         JsonObject root = new JsonObject();
         root.add("pack", pack);
         Files.writeString(dir.resolve("pack.mcmeta"), root.toString(), StandardCharsets.UTF_8);
      } catch (IOException e) {
         LOGGER.warn("[Venti] Custom Totem could not write its resource pack", e);
      }
   }

   public static CustomTotemModule get() {
      return Modules.get(CustomTotemModule.class);
   }
}
