package dev.venti.modules.youtube;

import dev.venti.module.Modules;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Pattern;

public final class YoutubeMedia {
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
   private static final Pattern NOISE = Pattern.compile(
      "\\s*[\\(\\[][^\\)\\]]*(official|video|audio|lyric|visualizer|music|clip|hd|4k|remaster|explicit|live|mv)[^\\)\\]]*[\\)\\]]",
      Pattern.CASE_INSENSITIVE
   );
   private static final Pattern CHANNEL_NOISE = Pattern.compile("(\\s*-\\s*Topic|VEVO|\\s*Official)$", Pattern.CASE_INSENSITIVE);
   private static String thumbFor = "";
   private static YoutubeThumbs THUMBS;
   private static byte[] thumb;

   private YoutubeMedia() {
   }

   public static Now now() {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      if (module == null || !module.isEnabled()) {
         return null;
      }

      YoutubeBridge.State state = module.state();
      if (!state.hasTab() || state.videoId().isEmpty() || state.title().isEmpty()) {
         return null;
      }

      String title = state.title().strip();
      String artist = CHANNEL_NOISE.matcher(state.channel().strip()).replaceAll("").strip();
      int dash = title.indexOf(" - ");
      if (dash > 0) {
         artist = title.substring(0, dash).strip();
         title = title.substring(dash + 3).strip();
      }

      title = NOISE.matcher(title).replaceAll("").strip();
      if (title.isEmpty()) {
         title = state.title().strip();
      }

      boolean playing = !state.paused() && !state.ended();
      return new Now(
         state.videoId(),
         title,
         artist,
         Math.round(state.duration() * 1000.0),
         Math.round(state.time() * 1000.0),
         System.currentTimeMillis(),
         playing,
         module.musicMode()
      );
   }

   public static synchronized byte[] thumbnail(String videoId) {
      if (videoId.equals(thumbFor)) {
         return thumb;
      }

      thumbFor = videoId;
      thumb = null;
      for (String name : new String[]{"maxresdefault", "hqdefault", "mqdefault"}) {
         try {
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://i.ytimg.com/vi/" + videoId + "/" + name + ".jpg")).timeout(Duration.ofSeconds(8)).GET().build();
            HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200 && response.body().length > 2000) {
               thumb = response.body();
               break;
            }
         } catch (Exception ignored) {
         }
      }

      return thumb;
   }

   public static boolean onMediaHud() {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      return module != null && module.isEnabled() && !module.hudVideo();
   }

   public static int picture(String videoId) {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      if (module != null && videoId.equals(YoutubeVideo.get().state().videoId())) {
         int texture = YoutubeVideo.get().textureId();
         if (texture != 0) {
            return texture;
         }
      }

      if (THUMBS == null) {
         THUMBS = new YoutubeThumbs();
      }

      var texture = THUMBS.get(videoId);
      return texture == null ? 0 : texture.id();
   }

   public static void stop() {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      if (module == null) {
         return;
      }

      module.stopEverywhere();
   }

   public static void seek(double seconds) {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      if (module != null) {
         module.control("seek", seconds);
      }
   }

   public static void pause() {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      if (module != null) {
         module.control("pause", 0.0);
      }
   }

   public static void togglePlayPause() {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      if (module != null) {
         module.control("toggle", 0.0);
      }
   }

   public static void next() {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      if (module != null) {
         module.next();
      }
   }

   public static void previous() {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      if (module != null) {
         module.control("prev", 0.0);
      }
   }

   public record Now(String videoId, String title, String artist, long durationMs, long positionMs, long sampledAtMs, boolean playing, boolean music) {
   }
}
