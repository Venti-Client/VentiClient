package dev.venti.modules.view;

import dev.venti.gui.image.PictureFrames;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Environment(EnvType.CLIENT)
final class CrosshairPicture {
   static final String BUILTIN = "builtin:";
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final int MAX_STILL_SIDE = 512;
   private static final int MAX_GIF_SIDE = 256;
   private static final int MAX_FRAMES = 200;
   private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(task -> {
      Thread thread = new Thread(task, "Venti crosshair loader");
      thread.setDaemon(true);
      return thread;
   });
   private static int generation;
   private String source = "";
   private volatile List<PictureFrames.Frame> frames;
   private volatile boolean failed;
   private final List<Identifier> textures = new ArrayList<>();
   private int[] ends = new int[0];
   private String built = "";
   private long startNanos;

   record Frame(Identifier texture, int width, int height) {
   }

   static byte[] read(String source) throws IOException {
      if (source.startsWith(BUILTIN)) {
         try (InputStream in = CrosshairPicture.class.getResourceAsStream("/assets/venti/crosshairs/" + source.substring(BUILTIN.length()) + ".png")) {
            if (in == null) {
               throw new IOException("Missing built-in crosshair " + source);
            }

            return in.readAllBytes();
         }
      }

      return Files.readAllBytes(CrosshairFiles.dir().resolve(source));
   }

   static String decodeName(String source) {
      return source.startsWith(BUILTIN) ? source.substring(BUILTIN.length()) + ".png" : source;
   }

   static List<PictureFrames.Frame> decode(String source, int maxFrames) throws IOException {
      String name = decodeName(source);
      boolean gif = name.toLowerCase(java.util.Locale.ROOT).endsWith(".gif");
      return PictureFrames.decode(read(source), name, gif ? MAX_GIF_SIDE : MAX_STILL_SIDE, gif ? Math.min(maxFrames, MAX_FRAMES) : 1);
   }

   void select(String next) {
      String wanted = next == null ? "" : next;
      if (!wanted.equals(this.source)) {
         this.source = wanted;
         this.release();
         this.frames = null;
         this.failed = false;
         if (!wanted.isBlank()) {
            LOADER.execute(() -> {
               try {
                  List<PictureFrames.Frame> decoded = decode(wanted, MAX_FRAMES);
                  if (wanted.equals(this.source)) {
                     this.frames = decoded;
                  }
               } catch (IOException | RuntimeException e) {
                  LOGGER.warn("[Venti] Could not load crosshair {}", wanted, e);
                  if (wanted.equals(this.source)) {
                     this.failed = true;
                  }
               }
            });
         }
      }
   }

   boolean failed() {
      return this.failed;
   }

   int[] nativeSize() {
      List<PictureFrames.Frame> list = this.frames;
      return list == null || list.isEmpty() ? null : new int[]{list.get(0).width(), list.get(0).height()};
   }

   Frame current(int width, int height, boolean sharp) {
      List<PictureFrames.Frame> list = this.frames;
      if (list == null || list.isEmpty()) {
         return null;
      }

      PictureFrames.Frame first = list.get(0);
      int texW = Math.min(width, first.width());
      int texH = Math.min(height, first.height());
      String key = this.source + "|" + texW + "x" + texH + "|" + (sharp ? "s" : "m");
      if (!key.equals(this.built)) {
         this.release();
         this.build(list, texW, texH, sharp);
         this.built = key;
         this.startNanos = System.nanoTime();
      }

      if (this.textures.isEmpty()) {
         return null;
      }

      int index = 0;
      int total = this.ends[this.ends.length - 1];
      if (this.textures.size() > 1 && total > 0) {
         long time = (System.nanoTime() - this.startNanos) / 1000000L % total;
         while (index < this.ends.length - 1 && this.ends[index] <= time) {
            index++;
         }
      }

      return new Frame(this.textures.get(index), texW, texH);
   }

   private void build(List<PictureFrames.Frame> list, int texW, int texH, boolean sharp) {
      int id = ++generation;
      this.ends = new int[list.size()];
      int time = 0;
      for (int i = 0; i < list.size(); i++) {
         PictureFrames.Frame frame = list.get(i);
         PictureFrames.Frame scaled = sharp ? PictureFrames.nearest(frame, texW, texH) : PictureFrames.smooth(frame, texW, texH);
         Identifier name = Identifier.fromNamespaceAndPath("venti", "crosshair/picture_" + id + "_" + i);
         Minecraft.getInstance().getTextureManager().register(name, new CrosshairTexture(name.toString(), texW, texH, scaled.argb()));
         this.textures.add(name);
         time += Math.max(20, frame.delayMs());
         this.ends[i] = time;
      }
   }

   void release() {
      if (!this.textures.isEmpty()) {
         for (Identifier name : this.textures) {
            Minecraft.getInstance().getTextureManager().release(name);
         }

         this.textures.clear();
      }

      this.built = "";
   }

   void clear() {
      this.release();
      this.source = "";
      this.frames = null;
      this.failed = false;
   }
}
