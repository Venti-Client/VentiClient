package dev.venti.modules.youtube;

import dev.venti.compat.Mc;
import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.gui.ClickGuiScreen;
import dev.venti.modules.spotify.SpotifyHud;
import dev.venti.modules.spotify.hud.VideoCard;
import net.minecraft.client.gui.screens.ChatScreen;
import dev.venti.imgui.ImGuiManager;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImDrawFlags;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.view.ViewKeys;
import dev.venti.util.VentiChat;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public final class YoutubeModule extends Module {
   private static final String[] EXTENSION_FILES = {"manifest.json", "background.js", "icon.png"};
   private final ModeSetting playIn = this.add("play-in", new ModeSetting("Play In", "Minecraft", "Minecraft", "Browser"));
   private final ModeSetting hudCard = this.add("hud-card", new ModeSetting("HUD Card", "Media HUD", "Media HUD", "Video Card", "Video Only"));
   private final NumberSetting hudX = this.add("hud-x", new NumberSetting("Video Card X %", 98.0F, 0.0F, 100.0F).step(0.1F));
   private final NumberSetting hudY = this.add("hud-y", new NumberSetting("Video Card Y %", 3.0F, 0.0F, 100.0F).step(0.1F));
   private final NumberSetting hudWidth = this.add("hud-width", new NumberSetting("Video Card Width", 360.0F, 120.0F, 2400.0F).step(1.0F));
   private boolean gamePlaying;
   private boolean browserPlaying;
   private String browserVideo = "";
   private String recordedVideo = "";
   private final BooleanSetting musicMode = this.add("music-mode", new BooleanSetting("Music Mode", false));
   private final VideoCard videoCard = new VideoCard();
   private int hudDrag;
   private boolean browserBass;
   private long browserBassAt;
   private float hudGrabX;
   private float hudGrabY;
   private final BooleanSetting blockAds = this.add("block-ads", new BooleanSetting("Block Ads In Minecraft Player", true));
   private final BooleanSetting autoNext = this.add("auto-next", new BooleanSetting("Play Up Next Automatically", true));
   private final KeyMapping key;
   private final List<YoutubeBridge.Video> queue = new ArrayList<>();
   private String advancedFrom = "";

   public YoutubeModule() {
      super("youtube", "YouTube", "Search YouTube and control your YouTube tab from inside Minecraft.", ModuleCategory.MISC, true);
      this.add("open-player", new ActionSetting("Open YouTube Player", this::open));
      this.add("install-extension", new ActionSetting("Install Browser Extension", this::installExtension));
      this.hudX.visibleWhen(this::hudVideo);
      this.hudY.visibleWhen(this::hudVideo);
      this.hudWidth.visibleWhen(this::hudVideo);
      this.group("Player/Player", this.playIn, this.musicMode, this.autoNext, this.blockAds);
      this.group("Player/HUD Card", this.hudCard, this.hudX, this.hudY, this.hudWidth);
      ImGuiManager.getInstance().addHudRenderer(this::renderHud, this::hudHasWork);
      this.key = ViewKeys.register("key.venti.youtube", 89);
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         while (this.key.consumeClick()) {
            if (this.isEnabled()) {
               this.open();
            }
         }

         if (this.isEnabled()) {
            YoutubeBridge.get().start();
            YoutubeVideo.get().tick();
            this.syncBrowserBass();
            this.pauseOther();
            this.recordHistory();
            this.autoAdvance();
         }
      });
   }

   public static YoutubeModule get() {
      return Modules.get(YoutubeModule.class);
   }

   @Override
   protected void onEnable() {
      YoutubeBridge.get().start();
   }

   @Override
   protected void onDisable() {
      YoutubeVideo.get().stop();
   }

   private void recordHistory() {
      YoutubeBridge.State state = this.state();
      if (!state.hasTab() || state.videoId().isEmpty() || state.title().isEmpty() || state.videoId().equals(this.recordedVideo)) {
         return;
      }

      if (state.time() < 3.0) {
         return;
      }

      this.recordedVideo = state.videoId();
      int total = (int)Math.round(state.duration());
      String length = total <= 0 ? "" : total >= 3600 ? String.format("%d:%02d:%02d", total / 3600, total / 60 % 60, total % 60) : String.format("%d:%02d", total / 60, total % 60);
      YoutubeHistory.get().add(new YoutubeBridge.Video(state.videoId(), state.title(), state.channel(), length, ""));
   }

   boolean musicMode() {
      return this.musicMode.get();
   }

   void setMusicMode(boolean value) {
      this.musicMode.set(value);
   }

   public static boolean adsBlocked() {
      YoutubeModule module = Modules.get(YoutubeModule.class);
      return module == null || module.blockAds.get();
   }

   private void syncBrowserBass() {
      YoutubeBridge bridge = YoutubeBridge.get();
      boolean want = bridge.connected() && !this.inMinecraft() && dev.venti.modules.visualiser.BassVisualiserModule.wantsYoutube();
      long now = System.currentTimeMillis();
      if (want != this.browserBass || want && now - this.browserBassAt > 5000L) {
         this.browserBass = want;
         this.browserBassAt = now;
         bridge.bass(want);
      }
   }

   private void pauseOther() {
      YoutubeBridge.State game = YoutubeVideo.get().state();
      YoutubeBridge bridge = YoutubeBridge.get();
      YoutubeBridge.State browser = bridge.connected() ? bridge.state() : YoutubeBridge.State.NONE;
      boolean gameNow = game.hasTab() && !game.paused() && !game.ended();
      boolean browserNow = browser.hasTab() && !browser.paused() && !browser.ended();
      boolean gameStarted = gameNow && !this.gamePlaying;
      boolean browserStarted = browserNow && (!this.browserPlaying || !browser.videoId().equals(this.browserVideo));
      if (gameStarted && browserNow) {
         bridge.control("pause", 0.0);
      } else if (browserStarted && gameNow) {
         YoutubeVideo.get().control("pause", 0.0);
      }

      this.gamePlaying = gameNow;
      this.browserPlaying = browserNow;
      this.browserVideo = browser.videoId();
   }

   boolean inMinecraft() {
      return "Minecraft".equals(this.playIn.get());
   }

   void setInMinecraft(boolean value) {
      this.playIn.set(value ? "Minecraft" : "Browser");
   }

   boolean hudVideo() {
      return !"Media HUD".equals(this.hudCard.get());
   }

   private boolean videoOnly() {
      return "Video Only".equals(this.hudCard.get());
   }

   private float hudHeight(float w, float s) {
      return this.videoOnly() ? w * 9.0F / 16.0F : VideoCard.height(w, s);
   }

   private boolean activeInGame() {
      YoutubeBridge.State game = YoutubeVideo.get().state();
      YoutubeBridge bridge = YoutubeBridge.get();
      YoutubeBridge.State web = bridge.connected() ? bridge.state() : YoutubeBridge.State.NONE;
      boolean gamePlays = game.hasTab() && !game.paused() && !game.ended();
      boolean webPlays = web.hasTab() && !web.paused() && !web.ended();
      if (gamePlays != webPlays) {
         return gamePlays;
      }

      if (this.inMinecraft()) {
         return game.hasTab() || !web.hasTab();
      }

      return !web.hasTab() && game.hasTab();
   }

   String hudCardName() {
      return this.hudCard.get();
   }

   void cycleHudCard() {
      String now = this.hudCard.get();
      this.hudCard.set("Media HUD".equals(now) ? "Video Card" : "Video Card".equals(now) ? "Video Only" : "Media HUD");
   }

   YoutubeBridge.State state() {
      if (this.activeInGame()) {
         return YoutubeVideo.get().state();
      }

      YoutubeBridge bridge = YoutubeBridge.get();
      return bridge.connected() ? bridge.state() : YoutubeBridge.State.NONE;
   }

   void control(String action, double value) {
      if (this.activeInGame()) {
         YoutubeVideo.get().control(action, value);
      } else {
         YoutubeBridge.get().control(action, value);
      }
   }

   void fullscreen() {
      if (YoutubeVideo.get().browser() != null) {
         Mc.setScreen(new YoutubeVideoScreen(Mc.screen()));
      }
   }

   void stopVideo() {
      YoutubeVideo.get().stop();
   }

   void stopEverywhere() {
      YoutubeVideo.get().stop();
      YoutubeBridge bridge = YoutubeBridge.get();
      if (bridge.connected()) {
         bridge.control("pause", 0.0);
      }
   }

   private boolean hudHasWork() {
      return this.isEnabled() && this.hudVideo() && (YoutubeMedia.now() != null || this.hudEditing()) && !(Mc.screen() instanceof YoutubeVideoScreen) && !Mc.hudHidden();
   }

   private boolean hudEditing() {
      return Mc.screen() instanceof YoutubeScreen || ClickGuiScreen.editingHud();
   }

   private void renderHud() {
      if (!this.hudHasWork()) {
         return;
      }

      float s = ImGuiManager.getInstance().uiScale();
      float sw = ImGui.getIO().getDisplaySizeX();
      float sh = ImGui.getIO().getDisplaySizeY();
      float w = Math.min(this.hudWidth.get() * s, sw);
      float h = this.hudHeight(w, s);
      float x = (sw - w) * this.hudX.get() / 100.0F;
      float y = (sh - h) * this.hudY.get() / 100.0F;
      ImDrawList dl = ImGui.getBackgroundDrawList();
      SpotifyHud card = SpotifyHud.get();
      float r = card.cornerRadius() * s;
      boolean chat = Mc.screen() instanceof ChatScreen;
      float mx = chat ? ImGui.getMousePosX() : -1.0F;
      float my = chat ? ImGui.getMousePosY() : -1.0F;
      if (this.videoOnly()) {
         YoutubeMedia.Now now = YoutubeMedia.now();
         int picture = now == null ? 0 : YoutubeMedia.picture(now.videoId());
         if (picture != 0) {
            dl.addImageRounded(picture, x, y, x + w, y + h, 0.0F, 0.0F, 1.0F, 1.0F, 0xFFFFFFFF, r, imgui.flag.ImDrawFlags.RoundCornersAll);
         } else {
            dl.addRectFilled(x, y, x + w, y + h, 0xC0000000, r);
         }

         dev.venti.modules.visualiser.BassVisualiser.drawYoutube(dl, x, y, w, h, r, s, card.accentColor());
      } else {
         this.videoCard.draw(dl, card, x, y, w, h, s, card.shadow(), mx, my);
         if (chat && ImGui.isMouseClicked(0)) {
            this.videoCard.click(mx, my);
         }
      }

      if (this.hudEditing()) {
         this.editHud(dl, x, y, w, h, sw, sh, s, r);
      } else {
         this.hudDrag = 0;
      }
   }

   private void editHud(ImDrawList dl, float x, float y, float w, float h, float sw, float sh, float s, float r) {
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      float grip = 16.0F * s;
      boolean overGrip = mx >= x + w - grip && mx <= x + w + 4.0F && my >= y + h - grip && my <= y + h + 4.0F;
      boolean over = mx >= x && mx <= x + w && my >= y && my <= y + h;
      boolean overUi = ImGui.isWindowHovered(1 | 2 | 4 | 8 | 32);
      if (this.hudDrag != 0) {
         if (ImGui.isMouseDown(0)) {
            if (this.hudDrag == 1) {
               float nx = Math.max(0.0F, Math.min(sw - w, mx - this.hudGrabX));
               float ny = Math.max(0.0F, Math.min(sh - h, my - this.hudGrabY));
               this.hudX.set(sw > w ? nx / (sw - w) * 100.0F : 0.0F);
               this.hudY.set(sh > h ? ny / (sh - h) * 100.0F : 0.0F);
            } else {
               float nw = Math.max(120.0F * s, Math.min(sw - x, mx - x + this.hudGrabX));
               this.resizeHud(nw, x, y, sw, sh, s);
            }
         } else {
            this.hudDrag = 0;
            this.settings().save();
         }
      } else if (over || overGrip) {
         if (!overUi) {
            float wheel = ImGui.getIO().getMouseWheel();
            if (wheel != 0.0F) {
               this.resizeHud(w * (1.0F + wheel * 0.08F), x, y, sw, sh, s);
               this.settings().save();
            }

            if (ImGui.isMouseClicked(0)) {
               this.hudDrag = overGrip ? 2 : 1;
               this.hudGrabX = overGrip ? x + w - mx : mx - x;
               this.hudGrabY = my - y;
            }
         }
      }

      boolean hot = this.hudDrag != 0 || over || overGrip;
      dl.addRect(x - 2.0F, y - 2.0F, x + w + 2.0F, y + h + 2.0F, hot ? 0xFFFFFFFF : 0x80FFFFFF, r + 2.0F, 0, 1.5F * s);
      int gc = this.hudDrag == 2 || overGrip ? 0xFFFFFFFF : 0xB0FFFFFF;
      dl.addTriangleFilled(x + w - 3.0F * s, y + h - grip, x + w - 3.0F * s, y + h - 3.0F * s, x + w - grip, y + h - 3.0F * s, gc);
      if (hot) {
         String hint = "Drag to move · corner or scroll to resize";
         float px = 12.0F * s;
         float tw = ImGuiManager.getInstance().smallFont().calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, hint);
         float hx = Math.max(4.0F, Math.min(sw - tw - 16.0F * s, x + (w - tw) * 0.5F - 8.0F * s));
         float hy = y > px + 20.0F * s ? y - px - 16.0F * s : y + h + 6.0F * s;
         dl.addRectFilled(hx, hy, hx + tw + 16.0F * s, hy + px + 10.0F * s, 0xC0000000, 6.0F * s);
         dl.addText(ImGuiManager.getInstance().smallFont(), Math.round(px), hx + 8.0F * s, hy + 5.0F * s, 0xFFFFFFFF, hint);
      }
   }

   private void resizeHud(float nw, float x, float y, float sw, float sh, float s) {
      nw = Math.max(120.0F * s, Math.min(sw, nw));
      float nh = this.hudHeight(nw, s);
      while (nh > sh && nw > 120.0F * s) {
         nw -= 10.0F * s;
         nh = this.hudHeight(nw, s);
      }

      this.hudWidth.set(nw / s);
      float nx = Math.max(0.0F, Math.min(sw - nw, x));
      float ny = Math.max(0.0F, Math.min(sh - nh, y));
      this.hudX.set(sw > nw ? nx / (sw - nw) * 100.0F : 0.0F);
      this.hudY.set(sh > nh ? ny / (sh - nh) * 100.0F : 0.0F);
   }

   void open() {
      YoutubeBridge.get().start();
      Mc.setScreen(new YoutubeScreen(this));
   }

   List<YoutubeBridge.Video> queue() {
      return this.queue;
   }

   void enqueue(YoutubeBridge.Video video) {
      this.queue.add(video);
   }

   void removeFromQueue(int index) {
      if (index >= 0 && index < this.queue.size()) {
         this.queue.remove(index);
      }
   }

   void playFromQueue(int index) {
      if (index >= 0 && index < this.queue.size()) {
         this.playNow(this.queue.remove(index));
      }
   }

   void playNow(YoutubeBridge.Video video) {
      this.advancedFrom = "";
      YoutubeHistory.get().add(video);
      if (this.inMinecraft()) {
         YoutubeVideo.get().play(video.videoId());
      } else {
         YoutubeBridge.get().play(video.videoId());
      }
   }

   void next() {
      if (!this.queue.isEmpty()) {
         this.playNow(this.queue.remove(0));
      } else {
         this.control("next", 0.0);
      }
   }

   private void autoAdvance() {
      YoutubeBridge.State state = this.state();
      if (!this.autoNext.get() || this.queue.isEmpty() || !state.hasTab() || state.videoId().isEmpty()) {
         return;
      }

      boolean finishing = state.ended() || state.duration() > 0.0 && state.time() >= state.duration() - 0.6 && !state.paused();
      if (finishing && !state.videoId().equals(this.advancedFrom)) {
         this.advancedFrom = state.videoId();
         YoutubeBridge.Video next = this.queue.remove(0);
         this.playNow(next);
         this.advancedFrom = state.videoId();
      }
   }

   static final int EXTENSION_BUILD = 2;

   static Path extensionDir() {
      return FabricLoader.getInstance().getConfigDir().resolve("venti").resolve("youtube-extension");
   }

   static void writeExtension(Path dir) throws IOException {
      Files.createDirectories(dir);
      for (String name : EXTENSION_FILES) {
         try (InputStream in = YoutubeModule.class.getResourceAsStream("/assets/venti/youtube-extension/" + name)) {
            if (in == null) {
               throw new IOException("missing " + name);
            }

            Files.copy(in, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
         }
      }
   }

   void installExtension() {
      Path dir = extensionDir();
      try {
         writeExtension(dir);
      } catch (IOException e) {
         VentiChat.info("Couldn't write the YouTube extension: " + e.getMessage());
         return;
      }

      String path = dir.toAbsolutePath().toString();
      Minecraft.getInstance().keyboardHandler.setClipboard(path);
      //? if >=26.3 {
      /*com.mojang.blaze3d.Blaze3D.openPath(dir);
      *///?} else {
      Util.getPlatform().openPath(dir);
      //?}
      VentiChat.info("YouTube extension saved, folder path copied. Chrome/Edge: chrome://extensions, Developer mode, Load unpacked. Firefox: about:debugging, This Firefox, Load Temporary Add-on, pick manifest.json.");
   }
}
