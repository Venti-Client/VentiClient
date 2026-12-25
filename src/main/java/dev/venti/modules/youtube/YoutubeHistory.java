package dev.venti.modules.youtube;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

final class YoutubeHistory {
   private static final int MAX = 60;
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final YoutubeHistory INSTANCE = new YoutubeHistory();
   private final List<YoutubeBridge.Video> played = new ArrayList<>();
   private boolean loaded;
   private volatile List<YoutubeBridge.Video> recommended = List.of();
   private volatile boolean loadingRecommended;
   private volatile String recommendedFor = "";

   private YoutubeHistory() {
   }

   static YoutubeHistory get() {
      return INSTANCE;
   }

   synchronized List<YoutubeBridge.Video> recent(int limit) {
      this.load();
      return List.copyOf(this.played.subList(0, Math.min(limit, this.played.size())));
   }

   synchronized void add(YoutubeBridge.Video video) {
      if (video == null || video.videoId().isEmpty() || video.title().isEmpty()) {
         return;
      }

      this.load();
      if (!this.played.isEmpty() && this.played.get(0).videoId().equals(video.videoId())) {
         YoutubeBridge.Video old = this.played.get(0);
         if (!old.length().isEmpty() || video.length().isEmpty()) {
            return;
         }
      }

      this.played.removeIf(v -> v.videoId().equals(video.videoId()));
      this.played.add(0, video);
      while (this.played.size() > MAX) {
         this.played.remove(this.played.size() - 1);
      }

      this.save();
   }

   List<YoutubeBridge.Video> recommended() {
      return this.recommended;
   }

   boolean loadingRecommended() {
      return this.loadingRecommended;
   }

   void refreshRecommended(String seed) {
      if (seed == null || seed.isEmpty() || seed.equals(this.recommendedFor) || this.loadingRecommended) {
         return;
      }

      this.recommendedFor = seed;
      this.loadingRecommended = true;
      Thread thread = new Thread(() -> {
         try {
            Set<String> skip = new HashSet<>();
            skip.add(seed);
            for (YoutubeBridge.Video video : this.recent(8)) {
               skip.add(video.videoId());
            }

            List<YoutubeBridge.Video> found = new ArrayList<>();
            for (YoutubeBridge.Video video : YoutubeSearch.mix(seed)) {
               if (skip.add(video.videoId())) {
                  found.add(video);
               }
            }

            this.recommended = List.copyOf(found);
         } catch (Exception e) {
            this.recommendedFor = "";
         } finally {
            this.loadingRecommended = false;
         }
      }, "Venti YouTube Recommended");
      thread.setDaemon(true);
      thread.start();
   }

   private void load() {
      if (this.loaded) {
         return;
      }

      this.loaded = true;
      try {
         Path path = path();
         if (Files.exists(path)) {
            List<YoutubeBridge.Video> list = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), new TypeToken<List<YoutubeBridge.Video>>() {}.getType());
            if (list != null) {
               for (YoutubeBridge.Video video : list) {
                  if (video != null && video.videoId() != null && video.title() != null) {
                     this.played.add(new YoutubeBridge.Video(video.videoId(), video.title(), nz(video.channel()), nz(video.length()), nz(video.views())));
                  }
               }
            }
         }
      } catch (Exception ignored) {
      }
   }

   private void save() {
      try {
         Path path = path();
         Files.createDirectories(path.getParent());
         Files.writeString(path, GSON.toJson(this.played), StandardCharsets.UTF_8);
      } catch (Exception ignored) {
      }
   }

   private static String nz(String value) {
      return value == null ? "" : value;
   }

   private static Path path() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("youtube-history.json");
   }
}
