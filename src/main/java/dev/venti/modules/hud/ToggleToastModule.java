package dev.venti.modules.hud;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import net.minecraft.client.Minecraft;

public final class ToggleToastModule extends Module {
   private static final int ON = 0x5BE37D;
   private static final int OFF = 0xFF5C6C;
   private final ModeSetting style = this.add("style", new ModeSetting("Style", "Pill", "Pill", "Card", "Switch", "Island", "Minimal"));
   private final ModeSetting position = this.add("position", new ModeSetting("Position", "Top", "Top", "Bottom"));
   private final NumberSetting duration = this.add("duration", new NumberSetting("Duration (s)", 1.6F, 0.6F, 5.0F).step(0.1F));
   private final BooleanSetting stateDot = this.add("state-dot", new BooleanSetting("On/Off Dot", true));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Scale", 1.0F, 0.6F, 2.0F).step(0.05F));
   private String name;
   private boolean on;
   private long shownAt;

   public ToggleToastModule() {
      super("toggle-toast", "Toggle Notifications", "Shows a small notification saying which module you toggled.", ModuleCategory.HUD, true);
      this.stateDot.visibleWhen(() -> this.style.is("Pill") || this.style.is("Island"));
   }

   public static ToggleToastModule get() {
      return Modules.get(ToggleToastModule.class);
   }

   public static void toggled(String moduleName, boolean enabled) {
      ToggleToastModule m = get();
      if (m != null && m.isEnabled()) {
         m.name = moduleName;
         m.on = enabled;
         m.shownAt = System.currentTimeMillis();
      }
   }

   public boolean hasWork() {
      if (!this.isEnabled() || this.name == null) {
         return false;
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && Mc.hudHidden()) {
         return false;
      }

      return System.currentTimeMillis() - this.shownAt < this.duration.get() * 1000.0F + 400L;
   }

   public void render() {
      if (!this.hasWork()) {
         return;
      }

      float t = (System.currentTimeMillis() - this.shownAt) / 1000.0F;
      float total = this.duration.get();
      float in = Math.min(1.0F, t / 0.2F);
      float out = clamp((total + 0.35F - t) / 0.35F);
      float a = Math.min(easeOut(in), out);
      if (a <= 0.01F) {
         return;
      }

      ImGuiManager gui = ImGuiManager.getInstance();
      Toast toast = new Toast(
         ImGui.getForegroundDrawList(), gui.hudTextFont(), gui.hudValueFont(), gui.uiScale() * this.scale.get(), a, in, t,
         ImGui.getIO().getDisplaySizeX(), ImGui.getIO().getDisplaySizeY(), HudModule.themeAccent() & 0xFFFFFF
      );
      switch (this.style.get()) {
         case "Card" -> this.card(toast);
         case "Switch" -> this.switchToast(toast);
         case "Island" -> this.island(toast);
         case "Minimal" -> this.minimal(toast);
         default -> this.pill(toast);
      }
   }

   private void pill(Toast c) {
      float s = c.s;
      int px = Math.round(19.0F * s);
      String prefix = "Toggled ";
      float prefixW = width(c.label, px, prefix);
      float nameW = width(c.bold, px, this.name);
      float dot = this.stateDot.get() ? 8.0F * s : 0.0F;
      float padX = 26.0F * s;
      float h = Math.round(48.0F * s);
      float w = Math.round(padX * 2.0F + (dot > 0.0F ? dot + 10.0F * s : 0.0F) + prefixW + nameW);
      float x = Math.round((c.screenW - w) * 0.5F);
      float y = this.top(c, h);
      float r = h * 0.5F;
      glass(c, x, y, w, h, r);
      float tx = x + padX;
      float ty = y + (h - px) * 0.5F;
      if (dot > 0.0F) {
         this.dot(c, tx + dot * 0.5F, y + h * 0.5F, dot);
         tx += dot + 10.0F * s;
      }

      text(c.dl, c.label, px, tx, ty, ink(0xB9B4C8, c.a), prefix);
      text(c.dl, c.bold, px, tx + prefixW, ty, ink(0xF4F1FA, c.a), this.name);
   }

   private void card(Toast c) {
      float s = c.s;
      int namePx = Math.round(18.0F * s);
      int subPx = Math.round(14.0F * s);
      String sub = this.on ? "Enabled" : "Disabled";
      float pad = 16.0F * s;
      float bar = 4.0F * s;
      float icon = 30.0F * s;
      float textW = Math.max(width(c.bold, namePx, this.name), width(c.label, subPx, sub));
      float w = Math.round(pad + icon + 12.0F * s + textW + pad + 6.0F * s);
      float h = Math.round(58.0F * s);
      float x = Math.round((c.screenW - w) * 0.5F);
      float y = this.top(c, h);
      float r = 10.0F * s;
      glass(c, x, y, w, h, r);
      int state = this.on ? ON : OFF;
      c.dl.addRectFilled(x + 6.0F * s, y + 12.0F * s, x + 6.0F * s + bar, y + h - 12.0F * s, ink(state, c.a), bar * 0.5F);
      float ix = x + pad;
      float iy = y + (h - icon) * 0.5F;
      c.dl.addRectFilled(ix, iy, ix + icon, iy + icon, ink(state, 0.16F * c.a), 8.0F * s);
      float cx = ix + icon * 0.5F;
      float cy = iy + icon * 0.5F;
      float rr = icon * 0.24F;
      float th = Math.max(1.5F, 2.0F * s);
      int mark = ink(state, c.a);
      if (this.on) {
         c.dl.addLine(cx - rr, cy, cx - rr * 0.25F, cy + rr * 0.75F, mark, th);
         c.dl.addLine(cx - rr * 0.25F, cy + rr * 0.75F, cx + rr, cy - rr * 0.7F, mark, th);
      } else {
         c.dl.addLine(cx - rr * 0.8F, cy - rr * 0.8F, cx + rr * 0.8F, cy + rr * 0.8F, mark, th);
         c.dl.addLine(cx + rr * 0.8F, cy - rr * 0.8F, cx - rr * 0.8F, cy + rr * 0.8F, mark, th);
      }

      float tx = ix + icon + 12.0F * s;
      float top = y + (h - namePx - 3.0F * s - subPx) * 0.5F;
      text(c.dl, c.bold, namePx, tx, top, ink(0xF4F1FA, c.a), this.name);
      text(c.dl, c.label, subPx, tx, top + namePx + 3.0F * s, ink(state, 0.9F * c.a), sub);
   }

   private void switchToast(Toast c) {
      float s = c.s;
      int px = Math.round(18.0F * s);
      float nameW = width(c.bold, px, this.name);
      float trackW = 38.0F * s;
      float trackH = 22.0F * s;
      float padX = 22.0F * s;
      float h = Math.round(48.0F * s);
      float w = Math.round(padX + nameW + 16.0F * s + trackW + padX * 0.7F);
      float x = Math.round((c.screenW - w) * 0.5F);
      float y = this.top(c, h);
      glass(c, x, y, w, h, h * 0.5F);
      text(c.dl, c.bold, px, x + padX, y + (h - px) * 0.5F, ink(0xF4F1FA, c.a), this.name);
      float flip = easeOut(clamp((c.t - 0.12F) / 0.28F));
      float k = this.on ? flip : 1.0F - flip;
      float tx = x + w - padX * 0.7F - trackW;
      float ty = y + (h - trackH) * 0.5F;
      int track = mix(0x3A3546, ON, k);
      c.dl.addRectFilled(tx, ty, tx + trackW, ty + trackH, ink(track, c.a), trackH * 0.5F);
      float knob = trackH - 6.0F * s;
      float kx = tx + 3.0F * s + (trackW - 6.0F * s - knob) * k;
      c.dl.addCircleFilled(kx + knob * 0.5F, ty + trackH * 0.5F + 1.0F * s, knob * 0.5F, ink(0x000000, 0.25F * c.a), 24);
      c.dl.addCircleFilled(kx + knob * 0.5F, ty + trackH * 0.5F, knob * 0.5F, ink(0xFFFFFF, c.a), 24);
   }

   private void island(Toast c) {
      float s = c.s;
      int px = Math.round(18.0F * s);
      String state = this.on ? "On" : "Off";
      float nameW = width(c.bold, px, this.name);
      float stateW = width(c.label, px, state);
      float dot = this.stateDot.get() ? 8.0F * s : 0.0F;
      float h = Math.round(44.0F * s);
      float full = Math.round(18.0F * s * 2.0F + (dot > 0.0F ? dot + 10.0F * s : 0.0F) + nameW + 14.0F * s + stateW);
      float grow = easeOut(clamp(c.t / 0.32F));
      float w = Math.round(h + (full - h) * grow);
      float x = Math.round((c.screenW - w) * 0.5F);
      float y = this.top(c, h);
      float r = h * 0.5F;
      c.dl.addRectFilled(x, y + 2.0F * s, x + w, y + h + 3.0F * s, ink(0x000000, 0.3F * c.a), r);
      c.dl.addRectFilled(x, y, x + w, y + h, ink(0x050507, 0.96F * c.a), r);
      float ca = c.a * clamp((c.t - 0.16F) / 0.2F);
      if (ca <= 0.01F) {
         return;
      }

      c.dl.pushClipRect(x, y, x + w, y + h, true);
      float tx = x + (w - full) * 0.5F + 18.0F * s;
      float ty = y + (h - px) * 0.5F;
      if (dot > 0.0F) {
         this.dot(c, tx + dot * 0.5F, y + h * 0.5F, dot);
         tx += dot + 10.0F * s;
      }

      text(c.dl, c.bold, px, tx, ty, ink(0xFFFFFF, ca), this.name);
      text(c.dl, c.label, px, tx + nameW + 14.0F * s, ty, ink(this.on ? ON : OFF, ca), state);
      c.dl.popClipRect();
   }

   private void minimal(Toast c) {
      float s = c.s;
      int px = Math.round(22.0F * s);
      int subPx = Math.round(15.0F * s);
      String state = this.on ? "enabled" : "disabled";
      float nameW = width(c.bold, px, this.name);
      float stateW = width(c.label, subPx, state);
      float gap = 8.0F * s;
      float w = nameW + gap + stateW;
      float h = px + 10.0F * s;
      float x = Math.round((c.screenW - w) * 0.5F);
      float y = this.top(c, h);
      float base = y + px;
      for (float[] o : new float[][]{{1.2F, 1.6F, 0.45F}, {0.0F, 2.2F, 0.25F}, {-1.0F, 1.0F, 0.2F}}) {
         text(c.dl, c.bold, px, x + o[0] * s, y + o[1] * s, ink(0x000000, o[2] * c.a), this.name);
         text(c.dl, c.label, subPx, x + nameW + gap + o[0] * s, base - subPx + o[1] * s, ink(0x000000, o[2] * c.a), state);
      }

      text(c.dl, c.bold, px, x, y, ink(0xFFFFFF, c.a), this.name);
      text(c.dl, c.label, subPx, x + nameW + gap, base - subPx, ink(this.on ? ON : OFF, c.a), state);
      float line = easeOut(clamp(c.t / 0.4F));
      float ly = y + px + 6.0F * s;
      float lw = w * line;
      float lx = x + (w - lw) * 0.5F;
      c.dl.addRectFilledMultiColor(lx, ly, lx + lw, ly + Math.max(1.5F, 2.0F * s), ink(c.accent, 0.0F), ink(c.accent, c.a), ink(c.accent, c.a), ink(c.accent, 0.0F));
   }

   private float top(Toast c, float h) {
      float slide = (1.0F - easeOut(c.in)) * 10.0F * c.s;
      return Math.round(this.position.is("Top") ? c.screenH * 0.11F - slide : c.screenH - h - c.screenH * 0.2F + slide);
   }

   private void dot(Toast c, float cx, float cy, float d) {
      int state = this.on ? ON : OFF;
      c.dl.addCircleFilled(cx, cy, d * 1.25F, ink(state, 0.22F * c.a), 20);
      c.dl.addCircleFilled(cx, cy, d * 0.5F, ink(state, c.a), 20);
   }

   private static void glass(Toast c, float x, float y, float w, float h, float r) {
      glass(c.dl, c.s, c.a, x, y, w, h, r);
   }

   static void glass(ImDrawList dl, float s, float a, float x, float y, float w, float h, float r) {
      dl.addRectFilled(x - 1.0F, y + 2.0F * s, x + w + 1.0F, y + h + 4.0F * s, ink(0x000000, 0.28F * a), r + 1.0F);
      dl.addRectFilled(x, y, x + w, y + h, ink(0x16111C, 0.86F * a), r);
      dl.addRectFilledMultiColor(x + r * 0.6F, y + 1.0F, x + w - r * 0.6F, y + h * 0.5F, ink(0xFFFFFF, 0.07F * a), ink(0xFFFFFF, 0.07F * a), ink(0xFFFFFF, 0.0F), ink(0xFFFFFF, 0.0F));
      dl.addRect(x + 0.5F, y + 0.5F, x + w - 0.5F, y + h - 0.5F, ink(0xFFFFFF, 0.16F * a), r, 0, Math.max(1.0F, s));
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

   static int ink(int rgb, float alpha) {
      int al = Math.round(clamp(alpha) * 255.0F);
      return al << 24 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16 & 0xFF;
   }

   private record Toast(ImDrawList dl, ImFont label, ImFont bold, float s, float a, float in, float t, float screenW, float screenH, int accent) {
   }
}
