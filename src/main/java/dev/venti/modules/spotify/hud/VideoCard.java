package dev.venti.modules.spotify.hud;

import dev.venti.modules.visualiser.BassVisualiser;
import dev.venti.imgui.ImGuiManager;
import dev.venti.modules.spotify.SpotifyHud;
import dev.venti.modules.youtube.YoutubeMedia;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.flag.ImDrawFlags;

public final class VideoCard {
   private static final int PREV = 0;
   private static final int PLAY = 1;
   private static final int NEXT = 2;
   private static final int STOP = 3;
   private final float[] buttons = new float[16];
   private float barX0;
   private float barX1;
   private float barY0;
   private float barY1;
   private long durationMs;
   private boolean drawn;
   private int clickFrame = -1;

   public static float height(float w, float s) {
      float pad = 8.0F * s;
      return pad + (w - pad * 2.0F) * 9.0F / 16.0F + 82.0F * s + pad;
   }

   public void draw(ImDrawList dl, SpotifyHud module, float x, float y, float w, float h, float s, boolean shadow, float mx, float my) {
      YoutubeMedia.Now now = YoutubeMedia.now();
      this.drawn = now != null;
      if (now == null) {
         now = new YoutubeMedia.Now("", "YouTube Video", "Nothing playing", 0L, 0L, System.currentTimeMillis(), false, false);
      }

      float radius = module.cornerRadius() * s;
      int fill = GuiPalette.abgr(GuiPalette.withAlpha(module.backgroundColor(), module.backgroundOpacity()));
      HudChrome.card(dl, fill, x, y, w, h, radius, 1.0F, shadow, s);
      BassVisualiser.drawYoutube(dl, x, y, w, h, radius, s, module.accentColor());
      float pad = 8.0F * s;
      float vx = x + pad;
      float vy = y + pad;
      float vw = w - pad * 2.0F;
      float vh = vw * 9.0F / 16.0F;
      float vr = Math.max(0.0F, radius - pad * 0.5F);
      dl.addRectFilled(vx, vy, vx + vw, vy + vh, 0xFF000000, vr);
      int picture = now.videoId().isEmpty() ? 0 : YoutubeMedia.picture(now.videoId());
      if (picture != 0) {
         dl.addImageRounded(picture, vx, vy, vx + vw, vy + vh, 0.0F, 0.0F, 1.0F, 1.0F, 0xFFFFFFFF, vr, ImDrawFlags.RoundCornersAll);
      }

      ImFont font = ImGuiManager.getInstance().hudTextFont();
      float tx = vx + 2.0F * s;
      float ty = vy + vh + 8.0F * s;
      float titlePx = 14.0F * s;
      float subPx = 12.0F * s;
      dl.addText(font, Math.round(titlePx), tx, ty, GuiPalette.abgr(module.titleColor()), fit(font, titlePx, now.title(), vw - 4.0F * s));
      if (module.showArtist() && !now.artist().isEmpty()) {
         dl.addText(font, Math.round(subPx), tx, ty + titlePx + 4.0F * s, GuiPalette.abgr(module.artistColor()), fit(font, subPx, now.artist(), vw - 4.0F * s));
      }

      long position = now.positionMs() + (now.playing() ? Math.max(0L, System.currentTimeMillis() - now.sampledAtMs()) : 0L);
      this.durationMs = now.durationMs();
      float progress = now.durationMs() > 0L ? Math.min(1.0F, position / (float)now.durationMs()) : 0.0F;
      float by = ty + titlePx + subPx + 16.0F * s;
      float th = 4.0F * s;
      this.barX0 = vx;
      this.barX1 = vx + vw;
      this.barY0 = by - 5.0F * s;
      this.barY1 = by + th + 5.0F * s;
      boolean barHover = mx >= this.barX0 && mx <= this.barX1 && my >= this.barY0 && my <= this.barY1;
      dl.addRectFilled(vx, by, vx + vw, by + th, 0x40FFFFFF, th);
      int accent = GuiPalette.abgr(module.accentColor());
      dl.addRectFilled(vx, by, vx + vw * progress, by + th, accent, th);
      if (barHover) {
         dl.addCircleFilled(vx + vw * progress, by + th * 0.5F, 5.0F * s, 0xFFFFFFFF);
      }

      String left = clock(position);
      String right = clock(now.durationMs());
      float cp = 10.5F * s;
      int dim = GuiPalette.abgr(GuiPalette.withAlpha(module.artistColor(), 0.8F));
      dl.addText(font, Math.round(cp), vx, by + th + 5.0F * s, dim, left);
      float rw = font.calcTextSizeAX(cp, Float.MAX_VALUE, 0.0F, right);
      dl.addText(font, Math.round(cp), vx + vw - rw, by + th + 5.0F * s, dim, right);
      float cy = by + th + 20.0F * s;
      float cx = x + w * 0.5F;
      float gap = 34.0F * s;
      float[] centers = {cx - gap * 1.5F, cx - gap * 0.5F, cx + gap * 0.5F, cx + gap * 1.5F};
      int ink = GuiPalette.abgr(module.titleColor());
      for (int i = 0; i < 4; i++) {
         float bx = centers[i];
         float r = 13.0F * s;
         this.buttons[i * 4] = bx - r;
         this.buttons[i * 4 + 1] = cy - r;
         this.buttons[i * 4 + 2] = bx + r;
         this.buttons[i * 4 + 3] = cy + r;
         boolean hover = mx >= bx - r && mx <= bx + r && my >= cy - r && my <= cy + r;
         if (i == PLAY) {
            dl.addCircleFilled(bx, cy, r, hover ? 0xFFFFFFFF : 0xE6FFFFFF);
         } else if (hover) {
            dl.addCircleFilled(bx, cy, r, 0x33FFFFFF);
         }

         int color = i == PLAY ? 0xFF000000 : ink;
         switch (i) {
            case PREV -> {
               dl.addRectFilled(bx - 6.0F * s, cy - 5.0F * s, bx - 4.0F * s, cy + 5.0F * s, color);
               dl.addTriangleFilled(bx + 5.0F * s, cy - 5.0F * s, bx + 5.0F * s, cy + 5.0F * s, bx - 4.0F * s, cy, color);
            }
            case PLAY -> {
               if (now.playing()) {
                  dl.addRectFilled(bx - 4.5F * s, cy - 5.0F * s, bx - 1.5F * s, cy + 5.0F * s, color, 1.0F * s);
                  dl.addRectFilled(bx + 1.5F * s, cy - 5.0F * s, bx + 4.5F * s, cy + 5.0F * s, color, 1.0F * s);
               } else {
                  dl.addTriangleFilled(bx - 3.5F * s, cy - 6.0F * s, bx - 3.5F * s, cy + 6.0F * s, bx + 6.0F * s, cy, color);
               }
            }
            case NEXT -> {
               dl.addRectFilled(bx + 4.0F * s, cy - 5.0F * s, bx + 6.0F * s, cy + 5.0F * s, color);
               dl.addTriangleFilled(bx - 5.0F * s, cy - 5.0F * s, bx - 5.0F * s, cy + 5.0F * s, bx + 4.0F * s, cy, color);
            }
            default -> dl.addRectFilled(bx - 5.0F * s, cy - 5.0F * s, bx + 5.0F * s, cy + 5.0F * s, color, 1.5F * s);
         }
      }
   }

   public boolean click(float mx, float my) {
      int frame = imgui.ImGui.getFrameCount();
      if (!this.drawn || frame == this.clickFrame) {
         return false;
      }

      this.clickFrame = frame;

      if (mx >= this.barX0 && mx <= this.barX1 && my >= this.barY0 && my <= this.barY1 && this.durationMs > 0L) {
         YoutubeMedia.seek((mx - this.barX0) / (this.barX1 - this.barX0) * this.durationMs / 1000.0);
         return true;
      }

      for (int i = 0; i < 4; i++) {
         if (mx >= this.buttons[i * 4] && mx <= this.buttons[i * 4 + 2] && my >= this.buttons[i * 4 + 1] && my <= this.buttons[i * 4 + 3]) {
            switch (i) {
               case PREV -> YoutubeMedia.previous();
               case PLAY -> YoutubeMedia.togglePlayPause();
               case NEXT -> YoutubeMedia.next();
               default -> YoutubeMedia.stop();
            }

            return true;
         }
      }

      return false;
   }

   private static String clock(long ms) {
      long total = Math.max(0L, ms / 1000L);
      return total >= 3600L ? String.format("%d:%02d:%02d", total / 3600L, total / 60L % 60L, total % 60L) : String.format("%d:%02d", total / 60L, total % 60L);
   }

   private static String fit(ImFont font, float px, String text, float max) {
      ImGuiManager.getInstance().requestGlyphs(text);
      if (font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, text) <= max) {
         return text;
      }

      String cut = text;
      while (cut.length() > 1 && font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, cut + "...") > max) {
         cut = cut.substring(0, cut.length() - 1);
      }

      return cut.strip() + "...";
   }
}
