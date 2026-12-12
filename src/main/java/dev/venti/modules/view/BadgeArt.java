package dev.venti.modules.view;

import dev.venti.gui.image.PictureFrames;
import dev.venti.gui.image.ThemeImages;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Environment(EnvType.CLIENT)
final class BadgeArt {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final int MAX_STILL_SIDE = 128;
   private static final int MAX_GIF_SIDE = 96;
   private static final int MAX_FRAMES = 200;
   private static final int EFFECT_SIDE = 64;
   private static final long UNUSED_MS = 8000L;
   private static final Map<String, BadgeArt> CACHE = new HashMap<>();
   private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(task -> {
      Thread thread = new Thread(task, "Venti badge loader");
      thread.setDaemon(true);
      return thread;
   });
   private static int generation;
   private static long lastPrune;
   private final String key;
   private volatile List<PictureFrames.Frame> frames;
   private volatile int pad;
   private volatile int imageW;
   private volatile int imageH;
   private volatile boolean failed;
   private final List<Identifier> textures = new ArrayList<>();
   private final List<ThemeImages.Texture> previews = new ArrayList<>();
   private int[] ends = new int[0];
   private long startNanos;
   private long lastUsed;

   record Frame(Identifier texture, int width, int height, int pad, int imageW, int imageH) {
   }

   record Preview(ThemeImages.Texture texture, int pad, int imageW, int imageH) {
   }

   private BadgeArt(String key) {
      this.key = key;
      this.startNanos = System.nanoTime();
   }

   static BadgeArt of(NametagBadges.Badge badge) {
      if (badge == null || badge.file == null || badge.file.isBlank()) {
         return null;
      }

      String key = badge.artKey();
      BadgeArt art = CACHE.get(key);
      if (art == null) {
         art = new BadgeArt(key);
         CACHE.put(key, art);
         art.load(badge.file, badge.effect, badge.color);
      }

      art.lastUsed = System.currentTimeMillis();
      prune();
      return art;
   }

   static void reload(String file) {
      Iterator<Map.Entry<String, BadgeArt>> it = CACHE.entrySet().iterator();
      while (it.hasNext()) {
         BadgeArt art = it.next().getValue();
         if (art.key.startsWith(file + "|")) {
            art.release();
            it.remove();
         }
      }
   }

   private static void prune() {
      long now = System.currentTimeMillis();
      if (now - lastPrune < 1000L) {
         return;
      }

      lastPrune = now;
      Iterator<Map.Entry<String, BadgeArt>> it = CACHE.entrySet().iterator();
      while (it.hasNext()) {
         BadgeArt art = it.next().getValue();
         if (now - art.lastUsed > UNUSED_MS) {
            art.release();
            it.remove();
         }
      }
   }

   boolean failed() {
      return this.failed;
   }

   boolean loading() {
      return this.frames == null && !this.failed;
   }

   int frameCount() {
      List<PictureFrames.Frame> list = this.frames;
      return list == null ? 0 : list.size();
   }

   int[] imageSize() {
      return this.frames == null ? null : new int[]{this.imageW, this.imageH};
   }

   private void load(String file, String effect, int color) {
      LOADER.execute(() -> {
         try {
            byte[] bytes = Files.readAllBytes(BadgeFiles.dir().resolve(file));
            boolean gif = file.toLowerCase(Locale.ROOT).endsWith(".gif");
            List<PictureFrames.Frame> decoded = PictureFrames.decode(bytes, file, gif ? MAX_GIF_SIDE : MAX_STILL_SIDE, gif ? MAX_FRAMES : 1);
            List<PictureFrames.Frame> out = new ArrayList<>(decoded.size());
            int padding = 0;
            int w = decoded.get(0).width();
            int h = decoded.get(0).height();
            for (PictureFrames.Frame frame : decoded) {
               BadgeEffects.Result result = BadgeEffects.apply(frame, effect, color, EFFECT_SIDE);
               out.add(result.frame());
               padding = result.pad();
               w = result.imageW();
               h = result.imageH();
            }

            this.pad = padding;
            this.imageW = w;
            this.imageH = h;
            this.frames = out;
         } catch (IOException | RuntimeException e) {
            LOGGER.warn("[Venti] Could not load badge {}", file, e);
            this.failed = true;
         }
      });
   }

   private int index() {
      int count = this.ends.length;
      if (count <= 1) {
         return 0;
      }

      int total = this.ends[count - 1];
      long time = (System.nanoTime() - this.startNanos) / 1000000L % total;
      int i = 0;
      while (i < count - 1 && this.ends[i] <= time) {
         i++;
      }

      return i;
   }

   private void timeline(List<PictureFrames.Frame> list) {
      if (this.ends.length != list.size()) {
         this.ends = new int[list.size()];
         int time = 0;
         for (int i = 0; i < list.size(); i++) {
            time += Math.max(20, list.get(i).delayMs());
            this.ends[i] = time;
         }

         this.startNanos = System.nanoTime();
      }
   }

   Frame current() {
      List<PictureFrames.Frame> list = this.frames;
      if (list == null || list.isEmpty()) {
         return null;
      }

      this.lastUsed = System.currentTimeMillis();
      if (this.textures.isEmpty()) {
         int id = ++generation;
         for (int i = 0; i < list.size(); i++) {
            PictureFrames.Frame frame = list.get(i);
            Identifier name = Identifier.fromNamespaceAndPath("venti", "badge/art_" + id + "_" + i);
            Minecraft.getInstance().getTextureManager().register(name, new CrosshairTexture(name.toString(), frame.width(), frame.height(), frame.argb()));
            this.textures.add(name);
         }
      }

      this.timeline(list);
      int i = Math.min(this.index(), this.textures.size() - 1);
      PictureFrames.Frame frame = list.get(i);
      return new Frame(this.textures.get(i), frame.width(), frame.height(), this.pad, this.imageW, this.imageH);
   }

   Preview preview() {
      List<PictureFrames.Frame> list = this.frames;
      if (list == null || list.isEmpty()) {
         return null;
      }

      this.lastUsed = System.currentTimeMillis();
      if (this.previews.isEmpty()) {
         for (PictureFrames.Frame frame : list) {
            this.previews.add(upload(frame));
         }
      }

      this.timeline(list);
      int i = Math.min(this.index(), this.previews.size() - 1);
      return new Preview(this.previews.get(i), this.pad, this.imageW, this.imageH);
   }

   private static ThemeImages.Texture upload(PictureFrames.Frame frame) {
      ByteBuffer rgba = MemoryUtil.memAlloc(frame.width() * frame.height() * 4);
      try {
         int[] argb = frame.argb();
         int[] swapped = new int[argb.length];
         for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            swapped[i] = p & 0xFF00FF00 | p >>> 16 & 0xFF | (p & 0xFF) << 16;
         }

         rgba.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(swapped);
         return ThemeImages.fromPixels(rgba, frame.width(), frame.height(), true);
      } finally {
         MemoryUtil.memFree(rgba);
      }
   }

   private void release() {
      for (Identifier name : this.textures) {
         Minecraft.getInstance().getTextureManager().release(name);
      }

      this.textures.clear();
      for (ThemeImages.Texture texture : this.previews) {
         ThemeImages.get().retireTexture(texture);
      }

      this.previews.clear();
   }
}
