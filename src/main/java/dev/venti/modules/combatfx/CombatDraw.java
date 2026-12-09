package dev.venti.modules.combatfx;

import dev.venti.gui.Theme;
import imgui.ImDrawList;
import imgui.ImFont;

final class CombatDraw {
   static final int FALLBACK_ACCENT = 0xFF8B5CF6;

   private CombatDraw() {
   }

   static int accent() {
      Theme theme = Theme.get();
      return theme != null ? theme.guiAccentArgb() | 0xFF000000 : FALLBACK_ACCENT;
   }

   static float clamp(float v) {
      return Math.max(0.0F, Math.min(1.0F, v));
   }

   static float easeOut(float t) {
      float k = 1.0F - clamp(t);
      return 1.0F - k * k * k;
   }

   static float easeOutBack(float t) {
      float x = clamp(t) - 1.0F;
      float c = 1.9F;
      return 1.0F + (c + 1.0F) * x * x * x + c * x * x;
   }

   static int ink(int argb, float alpha) {
      int a = Math.round(clamp(alpha * ((argb >>> 24) / 255.0F)) * 255.0F);
      return a << 24 | (argb & 0xFF) << 16 | (argb & 0xFF00) | argb >> 16 & 0xFF;
   }

   static int lighten(int argb, float k) {
      int r = argb >> 16 & 0xFF;
      int g = argb >> 8 & 0xFF;
      int b = argb & 0xFF;
      r = Math.round(r + (255 - r) * k);
      g = Math.round(g + (255 - g) * k);
      b = Math.round(b + (255 - b) * k);
      return argb & 0xFF000000 | r << 16 | g << 8 | b;
   }

   static float width(ImFont font, float px, String text) {
      return font != null ? font.calcTextSizeA(Math.max(1, Math.round(px)), Float.MAX_VALUE, 0.0F, text).x : text.length() * px * 0.55F;
   }

   static void text(ImDrawList dl, ImFont font, float px, float x, float y, int abgr, String text) {
      if (font != null) {
         dl.addText(font, Math.max(1, Math.round(px)), x, y, abgr, text);
      } else {
         dl.addText(x, y, abgr, text);
      }
   }

   static void outlinedText(ImDrawList dl, ImFont font, float px, float x, float y, int argb, float alpha, String text) {
      float o = Math.max(1.0F, px / 18.0F);
      int shadow = ink(0xFF000000, 0.5F * alpha);
      text(dl, font, px, x + o * 0.6F, y + o * 1.6F, ink(0xFF000000, 0.35F * alpha), text);
      text(dl, font, px, x - o, y, shadow, text);
      text(dl, font, px, x + o, y, shadow, text);
      text(dl, font, px, x, y - o, shadow, text);
      text(dl, font, px, x, y + o, shadow, text);
      text(dl, font, px, x, y, ink(argb, alpha), text);
   }

   static void heart(ImDrawList dl, float cx, float cy, float size, int abgr) {
      float r = size * 0.27F;
      float top = cy - size * 0.18F;
      dl.addCircleFilled(cx - r * 0.95F, top, r, abgr, 16);
      dl.addCircleFilled(cx + r * 0.95F, top, r, abgr, 16);
      dl.addTriangleFilled(cx - r * 1.92F, top + r * 0.28F, cx + r * 1.92F, top + r * 0.28F, cx, cy + size * 0.42F, abgr);
   }
}
