package dev.venti.modules.youtube;

import dev.venti.gui.image.ThemeImages;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

final class YoutubeThumbs {
   private static final int MAX = 96;
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).followRedirects(HttpClient.Redirect.NORMAL).build();
   private final ExecutorService workers = Executors.newFixedThreadPool(3, task -> {
      Thread thread = new Thread(task, "Venti YouTube Thumbs");
      thread.setDaemon(true);
      return thread;
   });
   private final Map<String, Entry> entries = new LinkedHashMap<>(64, 0.75F, true);

   ThemeImages.Texture get(String videoId) {
      if (videoId == null || videoId.isEmpty()) {
         return null;
      }

      Entry entry = this.entries.get(videoId);
      if (entry == null) {
         entry = new Entry();
         entry.loading = CompletableFuture.supplyAsync(() -> download(videoId), this.workers);
         this.entries.put(videoId, entry);
         this.evict();
      }

      if (entry.texture == null && entry.loading != null && entry.loading.isDone()) {
         Pixels pixels = entry.loading.getNow(null);
         entry.loading = null;
         if (pixels != null) {
            ByteBuffer buffer = MemoryUtil.memAlloc(pixels.rgba.length);
            try {
               buffer.put(pixels.rgba).flip();
               entry.texture = ThemeImages.fromPixels(buffer, pixels.width, pixels.height, false);
            } finally {
               MemoryUtil.memFree(buffer);
            }
         }
      }

      return entry.texture;
   }

   private void evict() {
      Iterator<Map.Entry<String, Entry>> it = this.entries.entrySet().iterator();
      while (this.entries.size() > MAX && it.hasNext()) {
         Entry old = it.next().getValue();
         if (old.texture != null) {
            GL11.glDeleteTextures(old.texture.id());
         }

         it.remove();
      }
   }

   private static Pixels download(String videoId) {
      try {
         HttpRequest request = HttpRequest.newBuilder(URI.create("https://i.ytimg.com/vi/" + videoId + "/mqdefault.jpg")).timeout(Duration.ofSeconds(10)).GET().build();
         HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
         if (response.statusCode() != 200) {
            return null;
         }

         BufferedImage image = ImageIO.read(new ByteArrayInputStream(response.body()));
         if (image == null) {
            return null;
         }

         int w = image.getWidth();
         int h = image.getHeight();
         int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
         byte[] rgba = new byte[w * h * 4];
         for (int i = 0; i < argb.length; i++) {
            int c = argb[i];
            rgba[i * 4] = (byte)(c >> 16);
            rgba[i * 4 + 1] = (byte)(c >> 8);
            rgba[i * 4 + 2] = (byte)c;
            rgba[i * 4 + 3] = (byte)0xFF;
         }

         return new Pixels(rgba, w, h);
      } catch (Exception e) {
         return null;
      }
   }

   private static final class Entry {
      CompletableFuture<Pixels> loading;
      ThemeImages.Texture texture;
   }

   private record Pixels(byte[] rgba, int width, int height) {
   }
}
