package dev.venti.modules.youtube;

import dev.venti.gui.Theme;
import dev.venti.gui.image.ThemeImages;
import dev.venti.imgui.ImGuiManager;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImDrawFlags;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiInputTextFlags;
import imgui.flag.ImGuiStyleVar;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImString;
import java.util.List;

final class YoutubeGui {
   private static final int PANEL = 0xF2141116;
   private static final int CARD = 0xFF1E1A21;
   private static final int CARD_HOVER = 0xFF2A2430;
   private static final int TEXT = 0xFFEDEDED;
   private static final int TEXT_DIM = 0xFF9C979E;
   private static final int TEXT_FAINT = 0xFF6E6A82;
   private static final int DIVIDER = 0x1AFFFFFF;
   private static final int RED = 0xFFFF3B47;
   private static final int GREEN = 0xFF5BD68A;
   private final YoutubeModule module;
   private final ImString query = new ImString(128);
   private final YoutubeThumbs thumbs = new YoutubeThumbs();
   private boolean focusSearch = true;
   private boolean closeRequested;
   private long volumeSentAt;
   private float dragVolume = -1.0F;
   private static float panelX = Float.NaN;
   private static float panelY;
   private static float panelW;
   private static float panelH;
   private int panelDrag;
   private float grabX;
   private float grabY;

   YoutubeGui(YoutubeModule module) {
      this.module = module;
   }

   boolean closeRequested() {
      return this.closeRequested;
   }

   void render() {
      YoutubeBridge bridge = YoutubeBridge.get();
      ImGuiManager ui = ImGuiManager.getInstance();
      float s = ui.uiScale();
      float sw = ImGui.getIO().getDisplaySizeX();
      float sh = ImGui.getIO().getDisplaySizeY();
      float minW = Math.min(600.0F * s, sw);
      float minH = Math.min(400.0F * s, sh);
      if (Float.isNaN(panelX)) {
         panelW = Math.min(760.0F * s, sw - 40.0F);
         panelH = Math.min(500.0F * s, sh - 40.0F);
         panelX = (sw - panelW) * 0.5F;
         panelY = (sh - panelH) * 0.5F;
      }

      this.movePanel(s, sw, sh, minW, minH);
      panelW = Math.max(minW, Math.min(sw, panelW));
      panelH = Math.max(minH, Math.min(sh, panelH));
      panelX = Math.max(0.0F, Math.min(sw - panelW, panelX));
      panelY = Math.max(0.0F, Math.min(sh - panelH, panelY));
      float w = panelW;
      float h = panelH;
      float x = panelX;
      float y = panelY;
      int accent = Theme.get().guiAccentArgb();
      ImFont big = ui.titleFont();
      ImFont mid = ui.moduleFont();
      ImFont small = ui.smallFont();
      ImGui.setNextWindowPos(x, y);
      ImGui.setNextWindowSize(w, h);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 0.0F);
      int flags = ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoResize | ImGuiWindowFlags.NoMove | ImGuiWindowFlags.NoCollapse
         | ImGuiWindowFlags.NoScrollbar | ImGuiWindowFlags.NoBackground | ImGuiWindowFlags.NoSavedSettings;
      if (ImGui.begin("##venti_youtube", flags)) {
         ImDrawList dl = ImGui.getWindowDrawList();
         dl.addRectFilled(x, y, x + w, y + h, abgr(PANEL), 14.0F * s);
         dl.addRect(x, y, x + w, y + h, abgr(0x22FFFFFF), 14.0F * s, 0, 1.0F);
         this.header(dl, bridge, x, y, w, s, big, small);
         float searchY = y + 58.0F * s;
         this.searchRow(bridge, x + 18.0F * s, searchY, w - 36.0F * s, s, accent);
         float bodyY = searchY + 46.0F * s;
         float footerH = 78.0F * s;
         float bodyH = y + h - footerH - bodyY - 8.0F * s;
         float queueW = 210.0F * s;
         if (!this.module.inMinecraft() && !bridge.connected()) {
            this.setup(dl, bridge, x + 18.0F * s, bodyY, w - 36.0F * s, bodyH, s, mid, small, accent);
         } else {
            this.results(bridge, x + 18.0F * s, bodyY, w - 36.0F * s - queueW - 12.0F * s, bodyH, s, mid, small, accent);
            this.queue(x + w - 18.0F * s - queueW, bodyY, queueW, bodyH, s, mid, small);
         }

         this.footer(dl, bridge, x, y + h - footerH, w, footerH, s, mid, small, accent);
         float grip = 14.0F * s;
         int gc = this.panelDrag == 2 || this.overGrip(x, y, w, h, s) ? 0xFFFFFFFF : 0x55FFFFFF;
         dl.addTriangleFilled(x + w - 4.0F * s, y + h - grip, x + w - 4.0F * s, y + h - 4.0F * s, x + w - grip, y + h - 4.0F * s, abgr(gc));
         if (this.panelDrag == 0 && ImGui.isMouseClicked(0) && !ImGui.isAnyItemHovered() && !ImGui.isAnyItemActive()) {
            float mx = ImGui.getMousePosX();
            float my = ImGui.getMousePosY();
            if (this.overGrip(x, y, w, h, s)) {
               this.panelDrag = 2;
               this.grabX = x + w - mx;
               this.grabY = y + h - my;
            } else if (mx >= x && mx <= x + w && my >= y && my <= y + 54.0F * s) {
               this.panelDrag = 1;
               this.grabX = mx - x;
               this.grabY = my - y;
            }
         }
      }

      ImGui.end();
      ImGui.popStyleVar(2);
   }

   private boolean overGrip(float x, float y, float w, float h, float s) {
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      float grip = 18.0F * s;
      return mx >= x + w - grip && mx <= x + w && my >= y + h - grip && my <= y + h;
   }

   private void movePanel(float s, float sw, float sh, float minW, float minH) {
      if (this.panelDrag == 0) {
         return;
      }

      if (!ImGui.isMouseDown(0)) {
         this.panelDrag = 0;
         return;
      }

      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      if (this.panelDrag == 1) {
         panelX = mx - this.grabX;
         panelY = my - this.grabY;
      } else {
         panelW = Math.max(minW, Math.min(sw - panelX, mx - panelX + this.grabX));
         panelH = Math.max(minH, Math.min(sh - panelY, my - panelY + this.grabY));
      }
   }

   private void header(ImDrawList dl, YoutubeBridge bridge, float x, float y, float w, float s, ImFont big, ImFont small) {
      float lx = x + 20.0F * s;
      float ly = y + 18.0F * s;
      dl.addRectFilled(lx, ly, lx + 30.0F * s, ly + 21.0F * s, abgr(RED), 6.0F * s);
      dl.addTriangleFilled(lx + 12.0F * s, ly + 6.0F * s, lx + 12.0F * s, ly + 15.0F * s, lx + 20.0F * s, ly + 10.5F * s, abgr(0xFFFFFFFF));
      dl.addText(big, Math.round(20.0F * s), lx + 40.0F * s, ly - 1.0F * s, abgr(TEXT), "YouTube");
      this.modeToggle(dl, lx + 132.0F * s, ly - 2.0F * s, s, small);
      String status;
      int dot;
      YoutubeVideo video = YoutubeVideo.get();
      if (this.module.inMinecraft()) {
         String loading = video.loadingText();
         if (video.error() != null) {
            status = video.error();
            dot = RED;
         } else if (loading != null) {
            status = loading;
            dot = 0xFFF2C14E;
         } else {
            status = video.browser() != null ? "Playing in Minecraft" : "Ready";
            dot = GREEN;
         }
      } else if (bridge.serverError() != null) {
         status = bridge.serverError();
         dot = RED;
      } else if (!bridge.connected()) {
         status = "Waiting for browser";
         dot = TEXT_FAINT;
      } else if (!bridge.state().hasTab()) {
         status = "Connected, no YouTube tab";
         dot = 0xFFF2C14E;
      } else {
         status = "Connected";
         dot = GREEN;
      }

      float px = Math.round(12.0F * s);
      float tw = small.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, status);
      float pillW = tw + 30.0F * s;
      float pr = x + w - 54.0F * s;
      float pt = y + 18.0F * s;
      dl.addRectFilled(pr - pillW, pt, pr, pt + 22.0F * s, abgr(0x14FFFFFF), 11.0F * s);
      dl.addCircleFilled(pr - pillW + 12.0F * s, pt + 11.0F * s, 3.5F * s, abgr(dot));
      dl.addText(small, Math.round(px), pr - pillW + 21.0F * s, pt + (22.0F * s - px) * 0.5F, abgr(TEXT_DIM), status);
      float bx = pr - pillW - 8.0F * s;
      if (this.module.inMinecraft() && video.browser() != null) {
         bx = this.pill(dl, "##yt_full", "Fullscreen", bx, pt, s, small, false);
         bx = this.pill(dl, "##yt_hud", this.module.hudCardName(), bx - 6.0F * s, pt, s, small, this.module.hudVideo());
         bx = this.pill(dl, "##yt_stop", "Stop", bx - 6.0F * s, pt, s, small, false) - 6.0F * s;
      }

      bx = this.pill(dl, "##yt_music", "Music", bx, pt, s, small, this.module.musicMode());
      if (!bridge.home()) {
         this.pill(dl, "##yt_home", "Home", bx - 6.0F * s, pt, s, small, false);
      }
      float cx = x + w - 30.0F * s;
      float cy = pt + 11.0F * s;
      ImGui.setCursorScreenPos(cx - 11.0F * s, cy - 11.0F * s);
      ImGui.invisibleButton("##yt_close", 22.0F * s, 22.0F * s);
      boolean hover = ImGui.isItemHovered();
      if (hover) {
         dl.addCircleFilled(cx, cy, 11.0F * s, abgr(0x1AFFFFFF));
      }

      float k = 4.5F * s;
      int ink = abgr(hover ? TEXT : TEXT_DIM);
      dl.addLine(cx - k, cy - k, cx + k, cy + k, ink, 1.6F * s);
      dl.addLine(cx - k, cy + k, cx + k, cy - k, ink, 1.6F * s);
      if (ImGui.isItemClicked()) {
         this.closeRequested = true;
      }
   }

   private float pill(ImDrawList dl, String id, String label, float right, float top, float s, ImFont font, boolean on) {
      float px = Math.round(12.0F * s);
      float w = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label) + 20.0F * s;
      float x = right - w;
      ImGui.setCursorScreenPos(x, top);
      ImGui.invisibleButton(id, w, 22.0F * s);
      boolean hover = ImGui.isItemHovered();
      int accent = Theme.get().guiAccentArgb();
      dl.addRectFilled(x, top, right, top + 22.0F * s, abgr(on ? accent : hover ? 0x2EFFFFFF : 0x14FFFFFF), 11.0F * s);
      dl.addText(font, Math.round(px), x + 10.0F * s, top + (22.0F * s - px) * 0.5F, abgr(on || hover ? TEXT : TEXT_DIM), label);
      if (ImGui.isItemClicked()) {
         switch (id) {
            case "##yt_full" -> {
               this.closeRequested = false;
               this.module.fullscreen();
            }
            case "##yt_hud" -> this.module.cycleHudCard();
            case "##yt_stop" -> this.module.stopVideo();
            case "##yt_music" -> {
               this.module.setMusicMode(!this.module.musicMode());
               this.module.settings().save();
               YoutubeBridge.get().goHome();
               this.query.set("");
            }
            case "##yt_home" -> {
               YoutubeBridge.get().goHome();
               this.query.set("");
            }
            default -> {
            }
         }
      }

      return x;
   }

   private void modeToggle(ImDrawList dl, float x, float y, float s, ImFont font) {
      String[] labels = {"Minecraft", "Browser"};
      float px = Math.round(12.0F * s);
      float segW = 78.0F * s;
      float h = 24.0F * s;
      dl.addRectFilled(x, y, x + segW * 2.0F, y + h, abgr(0x14FFFFFF), 12.0F * s);
      boolean minecraft = this.module.inMinecraft();
      for (int i = 0; i < 2; i++) {
         float sx = x + segW * i;
         boolean on = i == 0 == minecraft;
         ImGui.setCursorScreenPos(sx, y);
         ImGui.invisibleButton("##yt_mode" + i, segW, h);
         if (on) {
            dl.addRectFilled(sx + 2.0F * s, y + 2.0F * s, sx + segW - 2.0F * s, y + h - 2.0F * s, abgr(Theme.get().guiAccentArgb()), 10.0F * s);
         }

         float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, labels[i]);
         dl.addText(font, Math.round(px), sx + (segW - tw) * 0.5F, y + (h - px) * 0.5F, abgr(on ? TEXT : ImGui.isItemHovered() ? TEXT : TEXT_DIM), labels[i]);
         if (ImGui.isItemClicked()) {
            this.module.setInMinecraft(i == 0);
         }
      }
   }

   private void searchRow(YoutubeBridge bridge, float x, float y, float w, float s, int accent) {
      float buttonW = 92.0F * s;
      ImGui.setCursorScreenPos(x, y);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 14.0F * s, 9.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.FrameRounding, 10.0F * s);
      ImGui.pushStyleColor(ImGuiCol.FrameBg, abgr(0x14FFFFFF));
      ImGui.pushStyleColor(ImGuiCol.FrameBgHovered, abgr(0x1EFFFFFF));
      ImGui.pushStyleColor(ImGuiCol.FrameBgActive, abgr(0x24FFFFFF));
      ImGui.pushStyleColor(ImGuiCol.Text, abgr(TEXT));
      ImGui.pushStyleColor(ImGuiCol.TextDisabled, abgr(TEXT_FAINT));
      ImGui.setNextItemWidth(w - buttonW - 10.0F * s);
      if (this.focusSearch) {
         ImGui.setKeyboardFocusHere();
         this.focusSearch = false;
      }

      boolean enter = ImGui.inputTextWithHint("##yt_search", this.module.musicMode() ? "Search YouTube Music" : "Search YouTube", this.query, ImGuiInputTextFlags.EnterReturnsTrue);
      float fieldH = ImGui.getItemRectMaxY() - ImGui.getItemRectMinY();
      ImGui.popStyleColor(5);
      ImGui.popStyleVar(2);
      float bx = x + w - buttonW;
      ImGui.setCursorScreenPos(bx, y);
      ImGui.invisibleButton("##yt_go", buttonW, fieldH);
      boolean hover = ImGui.isItemHovered();
      ImDrawList dl = ImGui.getWindowDrawList();
      dl.addRectFilled(bx, y, bx + buttonW, y + fieldH, abgr(hover ? lighten(accent) : accent), 10.0F * s);
      ImFont font = ImGuiManager.getInstance().moduleFont();
      float px = Math.round(14.0F * s);
      String label = bridge.searching() ? "..." : "Search";
      float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label);
      dl.addText(font, Math.round(px), bx + (buttonW - tw) * 0.5F, y + (fieldH - px) * 0.5F, abgr(0xFFFFFFFF), label);
      String text = this.query.get().strip();
      if (enter || ImGui.isItemClicked()) {
         if (text.isEmpty()) {
            bridge.goHome();
         } else {
            bridge.search(text, this.module.musicMode());
         }

         this.focusSearch = enter;
      }
   }

   private void setup(ImDrawList dl, YoutubeBridge bridge, float x, float y, float w, float h, float s, ImFont mid, ImFont small, int accent) {
      dl.addRectFilled(x, y, x + w, y + h, abgr(CARD), 12.0F * s);
      float tx = x + 24.0F * s;
      float ty = y + 22.0F * s;
      dl.addText(mid, Math.round(17.0F * s), tx, ty, abgr(TEXT), "Connect your browser");
      ty += 30.0F * s;
      String[] steps = {
         "1.  Click Install Browser Extension below. A folder opens and its path is copied.",
         "2.  Chrome, Edge, Brave or Opera: open chrome://extensions, turn on Developer mode,",
         "     click Load unpacked and pick that folder.",
         "3.  Firefox: open about:debugging, click This Firefox, Load Temporary Add-on,",
         "     and pick manifest.json in that folder. Redo this after restarting Firefox.",
         "4.  Keep a YouTube tab open (or let Venti open one). This page connects by itself."
      };
      for (String step : steps) {
         dl.addText(small, Math.round(13.0F * s), tx, ty, abgr(TEXT_DIM), step);
         ty += 22.0F * s;
      }

      if (bridge.serverError() != null) {
         dl.addText(small, Math.round(13.0F * s), tx, ty + 4.0F * s, abgr(RED), bridge.serverError() + ". Close other Minecraft windows and reopen this one.");
         ty += 26.0F * s;
      }

      ty += 14.0F * s;
      float bw = 210.0F * s;
      float bh = 36.0F * s;
      ImGui.setCursorScreenPos(tx, ty);
      ImGui.invisibleButton("##yt_install", bw, bh);
      boolean hover = ImGui.isItemHovered();
      dl.addRectFilled(tx, ty, tx + bw, ty + bh, abgr(hover ? lighten(accent) : accent), 10.0F * s);
      float px = Math.round(14.0F * s);
      String label = "Install Browser Extension";
      float tw = mid.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label);
      dl.addText(mid, Math.round(px), tx + (bw - tw) * 0.5F, ty + (bh - px) * 0.5F, abgr(0xFFFFFFFF), label);
      if (ImGui.isItemClicked()) {
         this.module.installExtension();
      }
   }

   private void results(YoutubeBridge bridge, float x, float y, float w, float h, float s, ImFont mid, ImFont small, int accent) {
      ImGui.setCursorScreenPos(x, y);
      ImGui.pushStyleColor(ImGuiCol.ChildBg, abgr(0));
      ImGui.pushStyleColor(ImGuiCol.ScrollbarBg, abgr(0));
      ImGui.pushStyleColor(ImGuiCol.ScrollbarGrab, abgr(0x22FFFFFF));
      ImGui.pushStyleVar(ImGuiStyleVar.ScrollbarSize, 6.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 0.0F, 6.0F * s);
      ImGui.beginChild("##yt_results", w, h, false);
      ImDrawList dl = ImGui.getWindowDrawList();
      List<YoutubeBridge.Video> videos = bridge.results();
      String note = bridge.home() ? null : bridge.searching() ? "Searching..." : bridge.searchError() != null ? bridge.searchError() : videos.isEmpty() ? "Search for a song or video to get started." : null;
      if (note != null && (videos.isEmpty() || bridge.searching())) {
         dl.addText(small, Math.round(13.0F * s), x + 6.0F * s, y + 10.0F * s, abgr(TEXT_FAINT), note);
      } else if (bridge.home()) {
         this.home(dl, x, y, w, s, mid, small, accent);
      } else {
         float rowW = w - 10.0F * s;
         float rowH = 62.0F * s;
         String playing = this.module.state().videoId();
         for (int i = 0; i < videos.size(); i++) {
            this.row(dl, videos.get(i), "##yt_r" + i, rowW, rowH, s, mid, small, accent, playing);
         }
      }

      ImGui.endChild();
      ImGui.popStyleVar(2);
      ImGui.popStyleColor(3);
   }

   private void home(ImDrawList dl, float x, float y, float w, float s, ImFont mid, ImFont small, int accent) {
      float rowW = w - 10.0F * s;
      float rowH = 62.0F * s;
      String playing = this.module.state().videoId();
      YoutubeHistory history = YoutubeHistory.get();
      List<YoutubeBridge.Video> recent = history.recent(this.module.musicMode() ? 8 : 6);
      String seed = !playing.isEmpty() ? playing : recent.isEmpty() ? "" : recent.get(0).videoId();
      history.refreshRecommended(seed);
      if (recent.isEmpty()) {
         this.section(dl, "Recently Played", s, mid);
         this.note(dl, "Songs and videos you play show up here.", s, small);
      } else {
         this.section(dl, "Recently Played", s, mid);
         for (int i = 0; i < recent.size(); i++) {
            this.row(dl, recent.get(i), "##yt_h" + i, rowW, rowH, s, mid, small, accent, playing);
         }
      }

      ImGui.dummy(1.0F, 8.0F * s);
      this.section(dl, "Recommended", s, mid);
      List<YoutubeBridge.Video> picks = history.recommended();
      if (picks.isEmpty()) {
         this.note(dl, history.loadingRecommended() ? "Finding things you might like..." : seed.isEmpty() ? "Play something and recommendations appear here." : "No recommendations right now.", s, small);
      } else {
         for (int i = 0; i < picks.size(); i++) {
            this.row(dl, picks.get(i), "##yt_m" + i, rowW, rowH, s, mid, small, accent, playing);
         }
      }
   }

   private void section(ImDrawList dl, String title, float s, ImFont mid) {
      float cx = ImGui.getCursorScreenPosX();
      float cy = ImGui.getCursorScreenPosY();
      dl.addText(mid, Math.round(15.0F * s), cx + 4.0F * s, cy + 4.0F * s, abgr(TEXT), title);
      ImGui.dummy(1.0F, 26.0F * s);
   }

   private void note(ImDrawList dl, String text, float s, ImFont small) {
      float cx = ImGui.getCursorScreenPosX();
      float cy = ImGui.getCursorScreenPosY();
      dl.addText(small, Math.round(12.5F * s), cx + 4.0F * s, cy + 2.0F * s, abgr(TEXT_FAINT), text);
      ImGui.dummy(1.0F, 22.0F * s);
   }

   private void row(ImDrawList dl, YoutubeBridge.Video video, String id, float rowW, float rowH, float s, ImFont mid, ImFont small, int accent, String playing) {
      ImGui.invisibleButton(id, rowW, rowH);
      float rx = ImGui.getItemRectMinX();
      float ry = ImGui.getItemRectMinY();
      boolean hover = ImGui.isItemHovered();
      boolean current = video.videoId().equals(playing);
      dl.addRectFilled(rx, ry, rx + rowW, ry + rowH, abgr(hover ? CARD_HOVER : CARD), 10.0F * s);
      if (current) {
         dl.addRect(rx, ry, rx + rowW, ry + rowH, abgr(accent), 10.0F * s, 0, 1.5F * s);
      }

      float tx = rx + 7.0F * s;
      float ty = ry + 7.0F * s;
      float thumbW = 85.0F * s;
      float thumbH = 48.0F * s;
      this.thumb(dl, video.videoId(), tx, ty, thumbW, thumbH, 6.0F * s);
      if (!video.length().isEmpty()) {
         float lp = Math.round(10.0F * s);
         float lw = small.calcTextSizeAX(lp, Float.MAX_VALUE, 0.0F, video.length());
         dl.addRectFilled(tx + thumbW - lw - 8.0F * s, ty + thumbH - lp - 6.0F * s, tx + thumbW - 2.0F * s, ty + thumbH - 2.0F * s, abgr(0xCC000000), 3.0F * s);
         dl.addText(small, Math.round(lp), tx + thumbW - lw - 5.0F * s, ty + thumbH - lp - 4.5F * s, abgr(TEXT), video.length());
      }

      float queueBtn = 30.0F * s;
      float textX = tx + thumbW + 12.0F * s;
      float textW = rx + rowW - textX - queueBtn - 14.0F * s;
      float tp = Math.round(14.0F * s);
      dl.addText(mid, Math.round(tp), textX, ry + 12.0F * s, abgr(current ? accent : TEXT), fit(mid, tp, video.title(), textW));
      String sub = video.views().isEmpty() ? video.channel() : video.channel() + "  \u00b7  " + video.views();
      float sp = Math.round(12.0F * s);
      dl.addText(small, Math.round(sp), textX, ry + 34.0F * s, abgr(TEXT_DIM), fit(small, sp, sub, textW));
      float qx = rx + rowW - queueBtn - 10.0F * s;
      float qy = ry + (rowH - queueBtn) * 0.5F;
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      boolean onQueue = hover && mx >= qx && mx <= qx + queueBtn && my >= qy && my <= qy + queueBtn;
      if (hover) {
         dl.addRectFilled(qx, qy, qx + queueBtn, qy + queueBtn, abgr(onQueue ? 0x33FFFFFF : 0x14FFFFFF), 8.0F * s);
         float c = queueBtn * 0.5F;
         float k = 6.0F * s;
         dl.addLine(qx + c - k, qy + c, qx + c + k, qy + c, abgr(TEXT), 1.6F * s);
         dl.addLine(qx + c, qy + c - k, qx + c, qy + c + k, abgr(TEXT), 1.6F * s);
      }

      if (ImGui.isItemClicked()) {
         if (onQueue) {
            this.module.enqueue(video);
         } else {
            this.module.playNow(video);
         }
      }
   }

   private void queue(float x, float y, float w, float h, float s, ImFont mid, ImFont small) {
      ImDrawList dl = ImGui.getWindowDrawList();
      dl.addRectFilled(x, y, x + w, y + h, abgr(CARD), 12.0F * s);
      float px = Math.round(13.0F * s);
      dl.addText(mid, Math.round(px), x + 14.0F * s, y + 12.0F * s, abgr(TEXT), "Up Next");
      List<YoutubeBridge.Video> queue = this.module.queue();
      if (queue.isEmpty()) {
         dl.addText(small, Math.round(11.5F * s), x + 14.0F * s, y + 36.0F * s, abgr(TEXT_FAINT), "Hover a result, click +");
         return;
      }

      float rowH = 42.0F * s;
      float ry = y + 36.0F * s;
      int remove = -1;
      int jump = -1;
      for (int i = 0; i < queue.size() && ry + rowH <= y + h - 6.0F * s; i++) {
         YoutubeBridge.Video video = queue.get(i);
         float rx = x + 6.0F * s;
         float rw = w - 12.0F * s;
         ImGui.setCursorScreenPos(rx, ry);
         ImGui.invisibleButton("##yt_q" + i, rw, rowH - 4.0F * s);
         boolean hover = ImGui.isItemHovered();
         if (hover) {
            dl.addRectFilled(rx, ry, rx + rw, ry + rowH - 4.0F * s, abgr(CARD_HOVER), 8.0F * s);
         }

         this.thumb(dl, video.videoId(), rx + 5.0F * s, ry + 5.0F * s, 48.0F * s, 27.0F * s, 4.0F * s);
         float textX = rx + 60.0F * s;
         float textW = rw - 60.0F * s - 22.0F * s;
         float tp = Math.round(12.0F * s);
         dl.addText(small, Math.round(tp), textX, ry + 5.0F * s, abgr(TEXT), fit(small, tp, video.title(), textW));
         dl.addText(small, Math.round(10.5F * s), textX, ry + 21.0F * s, abgr(TEXT_FAINT), fit(small, Math.round(10.5F * s), video.channel(), textW));
         float xx = rx + rw - 12.0F * s;
         float xy = ry + (rowH - 4.0F * s) * 0.5F;
         boolean onX = hover && ImGui.getMousePosX() >= xx - 9.0F * s;
         if (hover) {
            float k = 3.5F * s;
            int ink = abgr(onX ? TEXT : TEXT_DIM);
            dl.addLine(xx - k, xy - k, xx + k, xy + k, ink, 1.4F * s);
            dl.addLine(xx - k, xy + k, xx + k, xy - k, ink, 1.4F * s);
         }

         if (ImGui.isItemClicked()) {
            if (onX) {
               remove = i;
            } else {
               jump = i;
            }
         }

         ry += rowH;
      }

      if (remove >= 0) {
         this.module.removeFromQueue(remove);
      } else if (jump >= 0) {
         this.module.playFromQueue(jump);
      }
   }

   private void footer(ImDrawList dl, YoutubeBridge bridge, float x, float y, float w, float h, float s, ImFont mid, ImFont small, int accent) {
      dl.addLine(x + 14.0F * s, y, x + w - 14.0F * s, y, abgr(DIVIDER), 1.0F);
      YoutubeBridge.State state = this.module.state();
      boolean has = state.hasTab() && !state.videoId().isEmpty();
      float tx = x + 18.0F * s;
      float ty = y + 14.0F * s;
      float thumbW = 80.0F * s;
      float thumbH = 45.0F * s;
      if (has) {
         this.thumb(dl, state.videoId(), tx, ty, thumbW, thumbH, 6.0F * s);
      } else {
         dl.addRectFilled(tx, ty, tx + thumbW, ty + thumbH, abgr(CARD), 6.0F * s);
      }

      float infoX = tx + thumbW + 12.0F * s;
      float infoW = 220.0F * s;
      float tp = Math.round(14.0F * s);
      dl.addText(mid, Math.round(tp), infoX, ty + 4.0F * s, abgr(has ? TEXT : TEXT_FAINT), fit(mid, tp, has ? state.title() : "Nothing playing", infoW));
      if (has) {
         float sp = Math.round(12.0F * s);
         dl.addText(small, Math.round(sp), infoX, ty + 25.0F * s, abgr(TEXT_DIM), fit(small, sp, state.channel(), infoW));
      }

      float center = x + w * 0.56F;
      float by = y + 26.0F * s;
      if (this.iconButton(dl, "##yt_prev", center - 44.0F * s, by, 15.0F * s, s, has)) {
         this.module.control("prev", 0.0);
      }

      drawPrev(dl, center - 44.0F * s, by, s, has);
      if (this.iconButton(dl, "##yt_play", center, by, 18.0F * s, s, has)) {
         this.module.control("toggle", 0.0);
      }

      dl.addCircleFilled(center, by, 17.0F * s, abgr(has ? 0xFFFFFFFF : 0x33FFFFFF));
      if (state.paused() || !has) {
         dl.addTriangleFilled(center - 4.5F * s, by - 7.0F * s, center - 4.5F * s, by + 7.0F * s, center + 7.5F * s, by, abgr(0xFF141116));
      } else {
         dl.addRectFilled(center - 6.0F * s, by - 6.5F * s, center - 2.0F * s, by + 6.5F * s, abgr(0xFF141116), 1.0F * s);
         dl.addRectFilled(center + 2.0F * s, by - 6.5F * s, center + 6.0F * s, by + 6.5F * s, abgr(0xFF141116), 1.0F * s);
      }

      if (this.iconButton(dl, "##yt_next", center + 44.0F * s, by, 15.0F * s, s, has)) {
         this.module.next();
      }

      drawNext(dl, center + 44.0F * s, by, s, has);
      float barX0 = infoX + infoW + 20.0F * s;
      float barX1 = x + w - 150.0F * s;
      float barY = y + 56.0F * s;
      float progress = has && state.duration() > 0.0 ? (float)Math.min(1.0, state.time() / state.duration()) : 0.0F;
      float lp = Math.round(10.5F * s);
      String left = has ? clock(state.time()) : "0:00";
      String right = has ? clock(state.duration()) : "0:00";
      float lw = small.calcTextSizeAX(lp, Float.MAX_VALUE, 0.0F, left);
      dl.addText(small, Math.round(lp), barX0 - lw - 8.0F * s, barY - lp * 0.5F, abgr(TEXT_FAINT), left);
      dl.addText(small, Math.round(lp), barX1 + 8.0F * s, barY - lp * 0.5F, abgr(TEXT_FAINT), right);
      ImGui.setCursorScreenPos(barX0, barY - 7.0F * s);
      ImGui.invisibleButton("##yt_seek", Math.max(1.0F, barX1 - barX0), 14.0F * s);
      boolean seekHover = ImGui.isItemHovered();
      if (has && ImGui.isItemClicked() && state.duration() > 0.0) {
         float f = Math.max(0.0F, Math.min(1.0F, (ImGui.getMousePosX() - barX0) / (barX1 - barX0)));
         this.module.control("seek", f * state.duration());
      }

      float th = (seekHover ? 5.0F : 3.5F) * s;
      dl.addRectFilled(barX0, barY - th * 0.5F, barX1, barY + th * 0.5F, abgr(0x26FFFFFF), th);
      dl.addRectFilled(barX0, barY - th * 0.5F, barX0 + (barX1 - barX0) * progress, barY + th * 0.5F, abgr(RED), th);
      if (seekHover && has) {
         dl.addCircleFilled(barX0 + (barX1 - barX0) * progress, barY, 6.0F * s, abgr(0xFFFFFFFF));
      }

      float vx0 = x + w - 112.0F * s;
      float vx1 = x + w - 22.0F * s;
      float vy = y + 30.0F * s;
      drawSpeaker(dl, vx0 - 16.0F * s, vy, s);
      ImGui.setCursorScreenPos(vx0, vy - 8.0F * s);
      ImGui.invisibleButton("##yt_volume", vx1 - vx0, 16.0F * s);
      float volume = this.dragVolume >= 0.0F ? this.dragVolume : (float)(state.volume() / 100.0);
      if (has && ImGui.isItemActive()) {
         this.dragVolume = Math.max(0.0F, Math.min(1.0F, (ImGui.getMousePosX() - vx0) / (vx1 - vx0)));
         volume = this.dragVolume;
         long now = System.currentTimeMillis();
         if (now - this.volumeSentAt > 80L) {
            this.volumeSentAt = now;
            this.module.control("volume", Math.round(this.dragVolume * 100.0F));
         }
      } else if (this.dragVolume >= 0.0F) {
         this.module.control("volume", Math.round(this.dragVolume * 100.0F));
         this.dragVolume = -1.0F;
      }

      dl.addRectFilled(vx0, vy - 2.0F * s, vx1, vy + 2.0F * s, abgr(0x26FFFFFF), 2.0F * s);
      dl.addRectFilled(vx0, vy - 2.0F * s, vx0 + (vx1 - vx0) * volume, vy + 2.0F * s, abgr(TEXT), 2.0F * s);
      dl.addCircleFilled(vx0 + (vx1 - vx0) * volume, vy, 5.0F * s, abgr(0xFFFFFFFF));
   }

   private boolean iconButton(ImDrawList dl, String id, float cx, float cy, float r, float s, boolean enabled) {
      ImGui.setCursorScreenPos(cx - r, cy - r);
      ImGui.invisibleButton(id, r * 2.0F, r * 2.0F);
      if (enabled && ImGui.isItemHovered()) {
         dl.addCircleFilled(cx, cy, r, abgr(0x1AFFFFFF));
      }

      return enabled && ImGui.isItemClicked();
   }

   private void thumb(ImDrawList dl, String videoId, float x, float y, float w, float h, float r) {
      ThemeImages.Texture texture = this.thumbs.get(videoId);
      if (texture == null) {
         dl.addRectFilled(x, y, x + w, y + h, abgr(0xFF2A2430), r);
      } else {
         dl.addImageRounded(texture.id(), x, y, x + w, y + h, 0.0F, 0.0F, 1.0F, 1.0F, abgr(0xFFFFFFFF), r, ImDrawFlags.RoundCornersAll);
      }
   }

   private static void drawPrev(ImDrawList dl, float cx, float cy, float s, boolean on) {
      int ink = abgr(on ? TEXT : TEXT_FAINT);
      dl.addRectFilled(cx - 7.0F * s, cy - 6.0F * s, cx - 5.0F * s, cy + 6.0F * s, ink);
      dl.addTriangleFilled(cx + 6.0F * s, cy - 6.0F * s, cx + 6.0F * s, cy + 6.0F * s, cx - 4.0F * s, cy, ink);
   }

   private static void drawNext(ImDrawList dl, float cx, float cy, float s, boolean on) {
      int ink = abgr(on ? TEXT : TEXT_FAINT);
      dl.addRectFilled(cx + 5.0F * s, cy - 6.0F * s, cx + 7.0F * s, cy + 6.0F * s, ink);
      dl.addTriangleFilled(cx - 6.0F * s, cy - 6.0F * s, cx - 6.0F * s, cy + 6.0F * s, cx + 4.0F * s, cy, ink);
   }

   private static void drawSpeaker(ImDrawList dl, float cx, float cy, float s) {
      int ink = abgr(TEXT_DIM);
      dl.addRectFilled(cx - 5.0F * s, cy - 2.5F * s, cx - 2.0F * s, cy + 2.5F * s, ink);
      dl.addTriangleFilled(cx - 2.0F * s, cy - 2.5F * s, cx + 3.0F * s, cy - 6.0F * s, cx - 2.0F * s, cy + 2.5F * s, ink);
      dl.addTriangleFilled(cx - 2.0F * s, cy + 2.5F * s, cx + 3.0F * s, cy - 6.0F * s, cx + 3.0F * s, cy + 6.0F * s, ink);
   }

   private static String fit(ImFont font, float px, String text, float maxW) {
      if (text == null) {
         return "";
      }

      ImGuiManager.getInstance().requestGlyphs(text);
      if (font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, text) <= maxW) {
         return text;
      }

      int lo = 0;
      int hi = text.length();
      while (lo < hi) {
         int mid = (lo + hi + 1) >>> 1;
         if (font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, text.substring(0, mid) + "...") <= maxW) {
            lo = mid;
         } else {
            hi = mid - 1;
         }
      }

      return text.substring(0, lo).stripTrailing() + "...";
   }

   private static String clock(double seconds) {
      int total = (int)Math.max(0.0, seconds);
      int h = total / 3600;
      int m = total / 60 % 60;
      int sec = total % 60;
      return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%d:%02d", m, sec);
   }

   private static int lighten(int argb) {
      int r = Math.min(255, (argb >> 16 & 0xFF) + 24);
      int g = Math.min(255, (argb >> 8 & 0xFF) + 24);
      int b = Math.min(255, (argb & 0xFF) + 24);
      return argb & 0xFF000000 | r << 16 | g << 8 | b;
   }

   private static int abgr(int argb) {
      return argb & 0xFF000000 | (argb & 0xFF) << 16 | argb & 0xFF00 | argb >> 16 & 0xFF;
   }
}
