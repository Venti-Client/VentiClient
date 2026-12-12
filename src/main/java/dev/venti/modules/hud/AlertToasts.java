package dev.venti.modules.hud;

import dev.venti.compat.Mc;
import dev.venti.imgui.ImGuiManager;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class AlertToasts {
   private static final int MAX = 4;
   private static final float SHOW = 3.6F;
   private static final float FADE = 0.35F;
   private static final List<Entry> ENTRIES = new ArrayList<>();

   private AlertToasts() {
   }

   public static void show(ItemStack icon, String title, String subtitle, int color) {
      show(icon, title, subtitle, color, SHOW);
   }

   public static void show(ItemStack icon, String title, String subtitle, int color, float seconds) {
      ImGuiManager.getInstance().requestGlyphs(title + subtitle);
      ENTRIES.add(0, new Entry(icon == null ? ItemStack.EMPTY : icon.copy(), title, subtitle == null ? "" : subtitle, color & 0xFFFFFF, System.currentTimeMillis(), seconds));
      while (ENTRIES.size() > MAX) {
         ENTRIES.remove(ENTRIES.size() - 1);
      }
   }

   public static boolean hasWork() {
      if (ENTRIES.isEmpty()) {
         return false;
      }

      long now = System.currentTimeMillis();
      ENTRIES.removeIf(e -> (now - e.shownAt) / 1000.0F > e.seconds + FADE + 0.1F);
      if (ENTRIES.isEmpty()) {
         return false;
      }

      Minecraft mc = Minecraft.getInstance();
      return mc.level == null || !Mc.hudHidden();
   }

   public static void render() {
      if (!hasWork()) {
         return;
      }

      ImGuiManager gui = ImGuiManager.getInstance();
      ImDrawList dl = ImGui.getForegroundDrawList();
      ImFont label = gui.hudTextFont();
      ImFont bold = gui.hudValueFont();
      float s = gui.uiScale() * 1.5F;
      float screenW = ImGui.getIO().getDisplaySizeX();
      float screenH = ImGui.getIO().getDisplaySizeY();
      long now = System.currentTimeMillis();
      float y = Math.round(screenH * 0.19F);
      for (Entry e : List.copyOf(ENTRIES)) {
         float t = (now - e.shownAt) / 1000.0F;
         float in = Math.min(1.0F, t / 0.25F);
         float out = clamp((e.seconds + FADE - t) / FADE);
         float a = Math.min(easeOut(in), out);
         if (a <= 0.01F) {
            continue;
         }

         int titlePx = Math.round(17.0F * s);
         int subPx = Math.round(14.0F * s);
         float pad = 14.0F * s;
         float icon = e.icon.isEmpty() ? 0.0F : 32.0F * s;
         float gap = icon > 0.0F ? 12.0F * s : 0.0F;
         float textW = Math.max(width(bold, titlePx, e.title), e.subtitle.isEmpty() ? 0.0F : width(label, subPx, e.subtitle));
         float w = Math.round(pad + 8.0F * s + icon + gap + textW + pad);
         float h = Math.round(e.subtitle.isEmpty() ? 48.0F * s : 58.0F * s);
         float slide = (1.0F - easeOut(in)) * 12.0F * s;
         float x = Math.round((screenW - w) * 0.5F);
         y -= slide;
         float r = 10.0F * s;
         ToggleToastModule.glass(dl, s, a, x, y, w, h, r);
         float bar = 4.0F * s;
         dl.addRectFilled(x + 6.0F * s, y + 12.0F * s, x + 6.0F * s + bar, y + h - 12.0F * s, ToggleToastModule.ink(e.color, a), bar * 0.5F);
         float ix = x + pad + 4.0F * s;
         if (icon > 0.0F) {
            float iy = y + (h - icon) * 0.5F;
            float pulse = t < 1.2F ? 0.5F + 0.5F * (float)Math.sin(t * 9.0F) : 0.0F;
            dl.addRectFilled(ix - 3.0F * s, iy - 3.0F * s, ix + icon + 3.0F * s, iy + icon + 3.0F * s, ToggleToastModule.ink(e.color, (0.14F + 0.12F * pulse) * a), 8.0F * s);
            GameIcons.draw(dl, e.icon, ix, iy, icon, a);
         }

         float tx = ix + icon + gap;
         if (e.subtitle.isEmpty()) {
            text(dl, bold, titlePx, tx, y + (h - titlePx) * 0.5F, ToggleToastModule.ink(0xF4F1FA, a), e.title);
         } else {
            float top = y + (h - titlePx - 3.0F * s - subPx) * 0.5F;
            text(dl, bold, titlePx, tx, top, ToggleToastModule.ink(0xF4F1FA, a), e.title);
            text(dl, label, subPx, tx, top + titlePx + 3.0F * s, ToggleToastModule.ink(mix(e.color, 0xFFFFFF, 0.35F), 0.92F * a), e.subtitle);
         }

         float life = clamp(1.0F - t / e.seconds);
         float lx0 = x + r;
         float lx1 = x + w - r;
         dl.addRectFilled(lx0, y + h - 3.0F * s, lx0 + (lx1 - lx0) * life, y + h - 2.0F * s, ToggleToastModule.ink(e.color, 0.55F * a), s);
         y += slide + (h + 8.0F * s) * easeOut(out);
      }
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

   private static float clamp(float v) {
      return Math.max(0.0F, Math.min(1.0F, v));
   }

   private static float easeOut(float t) {
      float k = 1.0F - t;
      return 1.0F - k * k * k;
   }

   private static int mix(int from, int to, float k) {
      int r = Math.round((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * k);
      int g = Math.round((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * k);
      int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * k);
      return r << 16 | g << 8 | b;
   }

   private record Entry(ItemStack icon, String title, String subtitle, int color, long shownAt, float seconds) {
   }
}
