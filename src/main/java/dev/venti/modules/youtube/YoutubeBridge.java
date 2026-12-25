package dev.venti.modules.youtube;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.venti.modules.visualiser.BassFeed;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class YoutubeBridge {
   public static final int PORT = 47863;
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final String MAGIC = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
   private static final int MAX_FRAME = 4 * 1024 * 1024;
   private static final YoutubeBridge INSTANCE = new YoutubeBridge();
   private final AtomicInteger searchIds = new AtomicInteger();
   private final Object sendLock = new Object();
   private volatile Socket client;
   private volatile boolean started;
   private volatile String serverError;
   private volatile State state = State.NONE;
   private volatile long stateAt;
   private volatile int resultsFor = -1;
   private volatile List<Video> results = List.of();
   private volatile String searchError;
   private volatile int wantedSearch = -1;

   private YoutubeBridge() {
   }

   public static YoutubeBridge get() {
      return INSTANCE;
   }

   public synchronized void start() {
      if (this.started) {
         return;
      }

      this.started = true;
      Thread thread = new Thread(this::serve, "Venti YouTube Bridge");
      thread.setDaemon(true);
      thread.start();
   }

   public boolean connected() {
      Socket socket = this.client;
      return socket != null && !socket.isClosed();
   }

   public String serverError() {
      return this.serverError;
   }

   public State state() {
      return this.state;
   }

   public long stateAge() {
      return System.currentTimeMillis() - this.stateAt;
   }

   public boolean searching() {
      return this.wantedSearch >= 0 && this.resultsFor != this.wantedSearch;
   }

   public List<Video> results() {
      return this.results;
   }

   public String searchError() {
      return this.searchError;
   }

   public boolean home() {
      return this.wantedSearch < 0;
   }

   public void goHome() {
      this.searchIds.incrementAndGet();
      this.wantedSearch = -1;
      this.resultsFor = -1;
      this.results = List.of();
      this.searchError = null;
   }

   public void search(String query) {
      this.search(query, false);
   }

   public void search(String query, boolean music) {
      int id = this.searchIds.incrementAndGet();
      this.wantedSearch = id;
      this.searchError = null;
      Thread thread = new Thread(() -> {
         List<Video> found;
         String error;
         try {
            found = music ? YoutubeSearch.music(query) : YoutubeSearch.search(query);
            error = found.isEmpty() ? "No results" : null;
         } catch (Exception e) {
            found = List.of();
            error = "Search failed, check your internet";
         }

         if (this.wantedSearch == id) {
            this.results = List.copyOf(found);
            this.searchError = error;
            this.resultsFor = id;
         }
      }, "Venti YouTube Search");
      thread.setDaemon(true);
      thread.start();
   }

   public void play(String videoId) {
      JsonObject message = new JsonObject();
      message.addProperty("type", "play");
      message.addProperty("videoId", videoId);
      this.send(message);
   }

   private int reloadsSent;

   public void bass(boolean on) {
      JsonObject message = new JsonObject();
      message.addProperty("type", "bass");
      message.addProperty("on", on);
      this.send(message);
   }

   public void control(String action, double value) {
      JsonObject message = new JsonObject();
      message.addProperty("type", "control");
      message.addProperty("action", action);
      message.addProperty("value", value);
      this.send(message);
   }

   private boolean send(JsonObject message) {
      Socket socket = this.client;
      if (socket == null || socket.isClosed()) {
         return false;
      }

      byte[] payload = message.toString().getBytes(StandardCharsets.UTF_8);
      try {
         synchronized (this.sendLock) {
            OutputStream out = socket.getOutputStream();
            out.write(0x81);
            if (payload.length < 126) {
               out.write(payload.length);
            } else if (payload.length < 65536) {
               out.write(126);
               out.write(payload.length >>> 8 & 0xFF);
               out.write(payload.length & 0xFF);
            } else {
               out.write(127);
               for (int shift = 56; shift >= 0; shift -= 8) {
                  out.write((int)((long)payload.length >>> shift & 0xFFL));
               }
            }

            out.write(payload);
            out.flush();
         }

         return true;
      } catch (IOException e) {
         this.drop(socket);
         return false;
      }
   }

   private void serve() {
      try (ServerSocket server = new ServerSocket(PORT, 4, InetAddress.getLoopbackAddress())) {
         while (true) {
            Socket socket = server.accept();
            Thread thread = new Thread(() -> this.handle(socket), "Venti YouTube Client");
            thread.setDaemon(true);
            thread.start();
         }
      } catch (IOException e) {
         this.serverError = "Port " + PORT + " is busy";
         LOGGER.warn("[Venti] YouTube bridge could not start: {}", e.toString());
      }
   }

   private void handle(Socket socket) {
      try {
         socket.setTcpNoDelay(true);
         InputStream in = socket.getInputStream();
         Map<String, String> headers = readHeaders(in);
         String origin = headers.getOrDefault("origin", "");
         String key = headers.get("sec-websocket-key");
         if (key == null || !(origin.startsWith("chrome-extension://") || origin.startsWith("moz-extension://") || origin.startsWith("extension://"))) {
            socket.getOutputStream().write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            socket.close();
            return;
         }

         String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key.trim() + MAGIC).getBytes(StandardCharsets.US_ASCII)));
         socket.getOutputStream()
            .write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n")
               .getBytes(StandardCharsets.US_ASCII));
         Socket previous = this.client;
         this.client = socket;
         if (previous != null && previous != socket) {
            closeQuietly(previous);
         }

         ByteArrayOutputStream message = new ByteArrayOutputStream();
         while (!socket.isClosed()) {
            int b0 = in.read();
            int b1 = in.read();
            if (b0 < 0 || b1 < 0) {
               break;
            }

            boolean fin = (b0 & 0x80) != 0;
            int opcode = b0 & 0x0F;
            long length = b1 & 0x7F;
            if (length == 126) {
               length = (long)readByte(in) << 8 | readByte(in);
            } else if (length == 127) {
               length = 0L;
               for (int i = 0; i < 8; i++) {
                  length = length << 8 | readByte(in);
               }
            }

            if (length > MAX_FRAME) {
               break;
            }

            byte[] mask = (b1 & 0x80) != 0 ? in.readNBytes(4) : null;
            byte[] data = in.readNBytes((int)length);
            if (data.length < length) {
               break;
            }

            if (mask != null) {
               for (int i = 0; i < data.length; i++) {
                  data[i] = (byte)(data[i] ^ mask[i & 3]);
               }
            }

            if (opcode == 8) {
               break;
            }

            if (opcode == 9) {
               synchronized (this.sendLock) {
                  OutputStream out = socket.getOutputStream();
                  out.write(0x8A);
                  out.write(data.length);
                  out.write(data);
                  out.flush();
               }
            } else if (opcode == 1 || opcode == 0) {
               message.write(data);
               if (message.size() > MAX_FRAME) {
                  break;
               }

               if (fin) {
                  this.receive(message.toString(StandardCharsets.UTF_8));
                  message.reset();
               }
            }
         }
      } catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
         LOGGER.debug("[Venti] YouTube bridge client ended: {}", e.toString());
      } finally {
         this.drop(socket);
      }
   }

   private void drop(Socket socket) {
      closeQuietly(socket);
      if (this.client == socket) {
         this.client = null;
         this.state = State.NONE;
      }
   }

   private void receive(String text) {
      JsonObject message = JsonParser.parseString(text).getAsJsonObject();
      String type = string(message, "type");
      if ("hello".equals(type)) {
         int build = message.has("build") && message.get("build").isJsonPrimitive() ? message.get("build").getAsInt() : 0;
         if (build < YoutubeModule.EXTENSION_BUILD && this.reloadsSent < 2) {
            this.reloadsSent++;
            try {
               YoutubeModule.writeExtension(YoutubeModule.extensionDir());
            } catch (java.io.IOException ignored) {
            }

            JsonObject reload = new JsonObject();
            reload.addProperty("type", "reload");
            this.send(reload);
         }

         return;
      }

      if ("bass".equals(type)) {
         BassFeed.submitBytes(BassFeed.Source.YOUTUBE, string(message, "bands"));
         return;
      }

      if ("state".equals(type)) {
         this.state = new State(
            bool(message, "hasTab"),
            string(message, "videoId"),
            string(message, "title"),
            string(message, "channel"),
            number(message, "time"),
            number(message, "duration"),
            bool(message, "paused"),
            bool(message, "ended"),
            number(message, "volume")
         );
         this.stateAt = System.currentTimeMillis();
      } else if ("results".equals(type)) {
         int id = message.has("id") ? message.get("id").getAsInt() : -1;
         if (id != this.wantedSearch) {
            return;
         }

         List<Video> found = new ArrayList<>();
         JsonElement items = message.get("items");
         if (items instanceof JsonArray array) {
            for (JsonElement each : array) {
               if (each instanceof JsonObject item) {
                  String videoId = string(item, "videoId");
                  if (!videoId.isEmpty()) {
                     found.add(new Video(videoId, string(item, "title"), string(item, "channel"), string(item, "length"), string(item, "views")));
                  }
               }
            }
         }

         this.results = List.copyOf(found);
         this.searchError = message.has("error") ? string(message, "error") : found.isEmpty() ? "No results" : null;
         this.resultsFor = id;
      }
   }

   private static Map<String, String> readHeaders(InputStream in) throws IOException {
      ByteArrayOutputStream raw = new ByteArrayOutputStream();
      int matched = 0;
      while (matched < 4) {
         int b = in.read();
         if (b < 0 || raw.size() > 16384) {
            throw new IOException("bad handshake");
         }

         raw.write(b);
         matched = b == (matched % 2 == 0 ? '\r' : '\n') ? matched + 1 : b == '\r' ? 1 : 0;
      }

      Map<String, String> headers = new HashMap<>();
      String[] lines = raw.toString(StandardCharsets.ISO_8859_1).split("\r\n");
      for (int i = 1; i < lines.length; i++) {
         int colon = lines[i].indexOf(':');
         if (colon > 0) {
            headers.put(lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT), lines[i].substring(colon + 1).trim());
         }
      }

      return headers;
   }

   private static int readByte(InputStream in) throws IOException {
      int b = in.read();
      if (b < 0) {
         throw new IOException("closed");
      }

      return b;
   }

   private static void closeQuietly(Socket socket) {
      try {
         socket.close();
      } catch (IOException ignored) {
      }
   }

   private static String string(JsonObject object, String key) {
      JsonElement value = object.get(key);
      return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
   }

   private static double number(JsonObject object, String key) {
      JsonElement value = object.get(key);
      try {
         return value != null && value.isJsonPrimitive() ? value.getAsDouble() : 0.0;
      } catch (NumberFormatException e) {
         return 0.0;
      }
   }

   private static boolean bool(JsonObject object, String key) {
      JsonElement value = object.get(key);
      return value != null && value.isJsonPrimitive() && value.getAsBoolean();
   }

   public record Video(String videoId, String title, String channel, String length, String views) {
   }

   public record State(boolean hasTab, String videoId, String title, String channel, double time, double duration, boolean paused, boolean ended, double volume) {
      public static final State NONE = new State(false, "", "", "", 0.0, 0.0, true, false, 100.0);
   }
}
