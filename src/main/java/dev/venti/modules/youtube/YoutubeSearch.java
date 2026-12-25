package dev.venti.modules.youtube;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class YoutubeSearch {
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
   private static final Pattern DATA = Pattern.compile("var ytInitialData\\s*=\\s*(\\{.+?\\});\\s*</script>", Pattern.DOTALL);
   private static final int MAX = 24;

   private YoutubeSearch() {
   }

   static List<YoutubeBridge.Video> search(String query) throws Exception {
      String url = "https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, StandardCharsets.UTF_8) + "&sp=EgIQAQ%253D%253D";
      HttpRequest request = HttpRequest.newBuilder(URI.create(url))
         .timeout(Duration.ofSeconds(12))
         .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Safari/537.36")
         .header("Accept-Language", "en-US,en;q=0.9")
         .header("Cookie", "SOCS=CAI; CONSENT=YES+1")
         .GET()
         .build();
      HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      Matcher matcher = DATA.matcher(response.body());
      if (!matcher.find()) {
         throw new IllegalStateException("YouTube didn't return results");
      }

      List<YoutubeBridge.Video> out = new ArrayList<>();
      collect(JsonParser.parseString(matcher.group(1)), out);
      return out;
   }

   static List<YoutubeBridge.Video> music(String query) throws Exception {
      JsonObject client = new JsonObject();
      client.addProperty("clientName", "WEB_REMIX");
      client.addProperty("clientVersion", "1.20251201.01.00");
      client.addProperty("hl", "en");
      JsonObject context = new JsonObject();
      context.add("client", client);
      JsonObject body = new JsonObject();
      body.add("context", context);
      body.addProperty("query", query);
      body.addProperty("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D");
      HttpRequest request = HttpRequest.newBuilder(URI.create("https://music.youtube.com/youtubei/v1/search?prettyPrint=false"))
         .timeout(Duration.ofSeconds(12))
         .header("Content-Type", "application/json")
         .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Safari/537.36")
         .header("Origin", "https://music.youtube.com")
         .header("Cookie", "SOCS=CAI")
         .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
         .build();
      HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      List<YoutubeBridge.Video> out = new ArrayList<>();
      collectSongs(JsonParser.parseString(response.body()), out);
      return out;
   }

   static List<YoutubeBridge.Video> mix(String videoId) throws Exception {
      String url = "https://www.youtube.com/watch?v=" + videoId + "&list=RD" + videoId;
      HttpRequest request = HttpRequest.newBuilder(URI.create(url))
         .timeout(Duration.ofSeconds(12))
         .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Safari/537.36")
         .header("Accept-Language", "en-US,en;q=0.9")
         .header("Cookie", "SOCS=CAI; CONSENT=YES+1")
         .GET()
         .build();
      HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      Matcher matcher = DATA.matcher(response.body());
      List<YoutubeBridge.Video> out = new ArrayList<>();
      if (matcher.find()) {
         collectPanel(JsonParser.parseString(matcher.group(1)), out);
      }

      return out;
   }

   private static void collectSongs(JsonElement node, List<YoutubeBridge.Video> out) {
      if (out.size() >= MAX || node == null) {
         return;
      }

      if (node instanceof JsonArray array) {
         for (JsonElement each : array) {
            collectSongs(each, out);
         }
      } else if (node instanceof JsonObject object) {
         if (object.get("musicResponsiveListItemRenderer") instanceof JsonObject r) {
            String videoId = r.get("playlistItemData") instanceof JsonObject data && data.has("videoId") ? data.get("videoId").getAsString() : null;
            if (videoId != null && r.get("flexColumns") instanceof JsonArray cols && !cols.isEmpty()) {
               String title = column(cols, 0);
               String[] parts = column(cols, 1).split(" \u2022 ");
               String artist = parts.length > 0 ? parts[0].strip() : "";
               String length = parts.length > 1 && parts[parts.length - 1].strip().matches("\\d+(:\\d+)+") ? parts[parts.length - 1].strip() : "";
               String plays = column(cols, 2);
               out.add(new YoutubeBridge.Video(videoId, title, artist, length, plays));
            }

            return;
         }

         for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            collectSongs(entry.getValue(), out);
         }
      }
   }

   private static String column(JsonArray cols, int index) {
      if (index >= cols.size() || !(cols.get(index) instanceof JsonObject col)) {
         return "";
      }

      return col.get("musicResponsiveListItemFlexColumnRenderer") instanceof JsonObject renderer ? text(renderer.get("text")) : "";
   }

   private static void collectPanel(JsonElement node, List<YoutubeBridge.Video> out) {
      if (out.size() >= 40 || node == null) {
         return;
      }

      if (node instanceof JsonArray array) {
         for (JsonElement each : array) {
            collectPanel(each, out);
         }
      } else if (node instanceof JsonObject object) {
         if (object.get("playlistPanelVideoRenderer") instanceof JsonObject v && v.has("videoId")) {
            out.add(new YoutubeBridge.Video(v.get("videoId").getAsString(), text(v.get("title")), text(v.get("longBylineText")), text(v.get("lengthText")), ""));
            return;
         }

         for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            collectPanel(entry.getValue(), out);
         }
      }
   }

   private static void collect(JsonElement node, List<YoutubeBridge.Video> out) {
      if (out.size() >= MAX || node == null) {
         return;
      }

      if (node instanceof JsonArray array) {
         for (JsonElement each : array) {
            collect(each, out);
         }
      } else if (node instanceof JsonObject object) {
         JsonElement renderer = object.get("videoRenderer");
         if (renderer instanceof JsonObject v && v.has("videoId")) {
            JsonElement owner = v.has("ownerText") ? v.get("ownerText") : v.has("longBylineText") ? v.get("longBylineText") : v.get("shortBylineText");
            JsonElement views = v.has("shortViewCountText") ? v.get("shortViewCountText") : v.get("viewCountText");
            out.add(new YoutubeBridge.Video(v.get("videoId").getAsString(), text(v.get("title")), text(owner), text(v.get("lengthText")), text(views)));
            return;
         }

         for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            collect(entry.getValue(), out);
         }
      }
   }

   private static String text(JsonElement node) {
      if (!(node instanceof JsonObject object)) {
         return "";
      }

      if (object.has("simpleText")) {
         return object.get("simpleText").getAsString();
      }

      if (object.get("runs") instanceof JsonArray runs) {
         StringBuilder builder = new StringBuilder();
         for (JsonElement run : runs) {
            if (run instanceof JsonObject r && r.has("text")) {
               builder.append(r.get("text").getAsString());
            }
         }

         return builder.toString();
      }

      return "";
   }
}
