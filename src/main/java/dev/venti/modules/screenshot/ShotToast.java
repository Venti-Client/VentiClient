package dev.venti.modules.screenshot;

import dev.venti.gui.Theme;
import dev.venti.imgui.ImGuiManager;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;

final class ShotToast {
   private static final int GREEN = 0x5BE37D;
   private static final int RED = 0xFF5C6C;
   private Thumb pending;
   private int texture;
   private int texW;
   private int texH;
   private boolean copied;
   private boolean saved;
   private boolean copyFailed;
   private boolean saveFailed;
   private String name = "";
   private long shownAt;

   record Thumb(ByteBuffer rgba, int width, int height) {
   }

   void show(Thumb thumb, boolean copied, boolean saved, boolean copyFailed, boolean saveFailed, String name) {
      this.pending = thumb;
      this.copied = copied;
      this.saved = saved;
      this.copyFailed = copyFailed;
      this.saveFailed = saveFailed;
      this.name = name == null ? "" : name;
      this.shownAt = System.currentTimeMillis();
   }

   boolean hasWork(float seconds) {
      return this.shownAt != 0L && System.currentTimeMillis() - this.shownAt < seconds * 1000.0F + 450L;
   }

   void render(float seconds, float scale, String position) {
      if (!this.hasWork(seconds)) {
         return;
      }

      this.upload();
      float t = (System.currentTimeMillis() - this.shownAt) / 1000.0F;
      float in = clamp(t / 0.28F);
      float a = Math.min(easeOut(in), clamp((seconds + 0.4F - t) / 0.4F));
      if (a <= 0.01F) {
         return;
      }

      ImGuiManager gui = ImGuiManager.getInstance();
      ImFont bold = gui.hudValueFont();
      ImFont label = gui.hudTextFont();
      float s = gui.uiScale() * scale;
      Theme theme = Theme.get();
      int accent = theme != null ? theme.guiAccentArgb() & 0xFFFFFF : 0xF0435A;
      int accent2 = theme != null ? theme.accent2Argb() & 0xFFFFFF : 0xD06BFF;
      float screenW = ImGui.getIO().getDisplaySizeX();
      float screenH = ImGui.getIO().getDisplaySizeY();
      float pad = 8.0F * s;
      float w = Math.round(268.0F * s);
      float imgW = w - pad * 2.0F;
      float imgH = this.texW > 0 ? Math.round(imgW * this.texH / this.texW) : Math.round(imgW * 9.0F / 16.0F);
      imgH = Math.min(imgH, imgW);
      int titlePx = Math.round(16.0F * s);
      int smallPx = Math.round(12.5F * s);
      float h = Math.round(pad + imgH + 9.0F * s + titlePx + 5.0F * s + smallPx + 11.0F * s + 3.0F * s);
      boolean right = position.endsWith("Right");
      boolean top = position.startsWith("Top");
      float margin = 14.0F * s;
      float slide = (1.0F - easeOut(in)) * 18.0F * s;
      float x = Math.round(right ? screenW - w - margin + slide : margin - slide);
      float y = Math.round(top ? screenH * 0.06F : screenH - h - screenH * 0.12F);
      float r = 12.0F * s;
      ImDrawList dl = ImGui.getForegroundDrawList();
      dl.addRectFilled(x - 2.0F * s, y + 2.0F * s, x + w + 2.0F * s, y + h + 6.0F * s, ink(0x000000, 0.22F * a), r + 2.0F * s);
      dl.addRectFilled(x - 1.0F, y + 1.0F * s, x + w + 1.0F, y + h + 3.0F * s, ink(0x000000, 0.25F * a), r + 1.0F);
      dl.addRectFilled(x, y, x + w, y + h, ink(0x16111C, 0.9F * a), r);
      dl.addRectFilledMultiColor(x + r * 0.6F, y + 1.0F, x + w - r * 0.6F, y + h * 0.4F, ink(0xFFFFFF, 0.06F * a), ink(0xFFFFFF, 0.06F * a), ink(0xFFFFFF, 0.0F), ink(0xFFFFFF, 0.0F));
      dl.addRect(x + 0.5F, y + 0.5F, x + w - 0.5F, y + h - 0.5F, ink(0xFFFFFF, 0.15F * a), r, 0, Math.max(1.0F, s));
      float ix = x + pad;
      float iy = y + pad;
      float ir = 7.0F * s;
      float flash = 1.0F - clamp(t / 0.45F);
      if (this.texture != 0) {
         dl.addImageRounded(this.texture, ix, iy, ix + imgW, iy + imgH, 0.0F, 0.0F, 1.0F, 1.0F, ink(0xFFFFFF, a), ir);
      } else {
         dl.addRectFilled(ix, iy, ix + imgW, iy + imgH, ink(0x2A2433, a), ir);
      }

      if (flash > 0.0F) {
         dl.addRectFilled(ix, iy, ix + imgW, iy + imgH, ink(0xFFFFFF, 0.55F * flash * a), ir);
      }

      dl.addRect(ix, iy, ix + imgW, iy + imgH, ink(0xFFFFFF, 0.12F * a), ir, 0, 1.0F);
      float ty = iy + imgH + 9.0F * s;
      text(dl, bold, titlePx, ix + 2.0F * s, ty, ink(0xF4F1FA, a), "Screenshot");
      float cx = x + w - pad;
      if (this.saved || this.saveFailed) {
         cx = this.chip(dl, label, smallPx, cx, ty + (titlePx - smallPx) * 0.5F - 3.0F * s, s, a, this.saved ? "Saved" : "Not saved", this.saved ? accent2 : RED);
         cx -= 5.0F * s;
      }

      if (this.copied || this.copyFailed) {
         this.chip(dl, label, smallPx, cx, ty + (titlePx - smallPx) * 0.5F - 3.0F * s, s, a, this.copied ? "Copied" : "Copy failed", this.copied ? GREEN : RED);
      }

      float ny = ty + titlePx + 5.0F * s;
      String hint = "Open from chat";
      float hintW = width(label, smallPx, hint);
      String shown = ellipsize(label, smallPx, this.name, imgW - hintW - 14.0F * s);
      text(dl, label, smallPx, ix + 2.0F * s, ny, ink(0xB9B4C8, 0.9F * a), shown);
      text(dl, label, smallPx, x + w - pad - hintW, ny, ink(0x8C88A3, 0.9F * a), hint);
      float left = clamp(1.0F - t / Math.max(0.1F, seconds));
      float by = y + h - 6.0F * s;
      float bw = (w - r * 2.0F) * left;
      dl.addRectFilled(x + r, by, x + w - r, by + 2.0F * s, ink(0xFFFFFF, 0.06F * a), s);
      if (bw > 1.0F) {
         dl.addRectFilledMultiColor(x + r, by, x + r + bw, by + 2.0F * s, ink(accent, a), ink(accent2, a), ink(accent2, a), ink(accent, a));
      }
   }

   private float chip(ImDrawList dl, ImFont font, int px, float rightX, float y, float s, float a, String text, int color) {
      float tw = width(font, px, text);
      float dot = 5.0F * s;
      float cw = 9.0F * s + dot + 5.0F * s + tw + 9.0F * s;
      float ch = px + 6.0F * s;
      float x = rightX - cw;
      dl.addRectFilled(x, y, rightX, y + ch, ink(color, 0.16F * a), ch * 0.5F);
      dl.addRect(x, y, rightX, y + ch, ink(color, 0.35F * a), ch * 0.5F, 0, 1.0F);
      dl.addCircleFilled(x + 9.0F * s + dot * 0.5F, y + ch * 0.5F, dot * 0.5F, ink(color, a), 12);
      text(dl, font, px, x + 9.0F * s + dot + 5.0F * s, y + 3.0F * s, ink(lighten(color), a), text);
      return x;
   }

   private void upload() {
      Thumb thumb = this.pending;
      if (thumb == null) {
         return;
      }

      this.pending = null;
      if (this.texture != 0) {
         GL11.glDeleteTextures(this.texture);
         this.texture = 0;
      }

      int prevTexture = GL11.glGetInteger(32873);
      int prevUnpack = GL11.glGetInteger(35055);
      int prevAlignment = GL11.glGetInteger(3317);
      int prevRowLength = GL11.glGetInteger(3314);
      int prevSkipPixels = GL11.glGetInteger(3316);
      int prevSkipRows = GL11.glGetInteger(3315);
      try {
         GL15.glBindBuffer(35052, 0);
         GL11.glPixelStorei(3317, 4);
         GL11.glPixelStorei(3314, 0);
         GL11.glPixelStorei(3316, 0);
         GL11.glPixelStorei(3315, 0);
         int id = GL11.glGenTextures();
         GL11.glBindTexture(3553, id);
         GL11.glTexParameteri(3553, 10241, 9729);
         GL11.glTexParameteri(3553, 10240, 9729);
         GL11.glTexParameteri(3553, 10242, 33071);
         GL11.glTexParameteri(3553, 10243, 33071);
         GL11.glTexImage2D(3553, 0, 32856, thumb.width, thumb.height, 0, 6408, 5121, thumb.rgba);
         this.texture = id;
         this.texW = thumb.width;
         this.texH = thumb.height;
      } finally {
         GL11.glBindTexture(3553, prevTexture);
         GL15.glBindBuffer(35052, prevUnpack);
         GL11.glPixelStorei(3317, prevAlignment);
         GL11.glPixelStorei(3314, prevRowLength);
         GL11.glPixelStorei(3316, prevSkipPixels);
         GL11.glPixelStorei(3315, prevSkipRows);
      }
   }

   private static String ellipsize(ImFont font, int px, String text, float max) {
      if (width(font, px, text) <= max) {
         return text;
      }

      String cut = text;
      while (cut.length() > 1 && width(font, px, cut + "...") > max) {
         cut = cut.substring(0, cut.length() - 1);
      }

      return cut + "...";
   }

   private static float width(ImFont font, int px, String text) {
      return font != null ? font.calcTextSizeA(px, Float.MAX_VALUE, 0.0F, text).x : text.length() * px * 0.55F;
   }

   private static void text(ImDrawList dl, ImFont font, int px, float x, float y, int color, String text) {
      if (font != null) {
         dl.addText(font, px, x, y, color, text);
      } else {
         dl.addText(x, y, color, text);
      }
   }

   private static int lighten(int rgb) {
      int r = (rgb >> 16 & 0xFF) + (255 - (rgb >> 16 & 0xFF)) / 2;
      int g = (rgb >> 8 & 0xFF) + (255 - (rgb >> 8 & 0xFF)) / 2;
      int b = (rgb & 0xFF) + (255 - (rgb & 0xFF)) / 2;
      return r << 16 | g << 8 | b;
   }

   private static float clamp(float v) {
      return Math.max(0.0F, Math.min(1.0F, v));
   }

   private static float easeOut(float t) {
      float k = 1.0F - t;
      return 1.0F - k * k * k;
   }

   private static int ink(int rgb, float alpha) {
      int al = Math.round(clamp(alpha) * 255.0F);
      return al << 24 | (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF;
   }
}
