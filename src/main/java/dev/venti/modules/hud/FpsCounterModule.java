package dev.venti.modules.hud;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.spotify.SpotifyHud;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import net.minecraft.client.Minecraft;

public final class FpsCounterModule extends Module {
   private static final float TEXT_PX = 17.0F;
   private static final float PAD_X = 14.0F;
   private static final float HEIGHT = 34.0F;
   private static final int SAMPLES = 28;
   private final ModeSetting style = this.add("style", new ModeSetting("Style", "Venti", "Venti", "Original"));
   private final BooleanSetting graph = this.add("graph", new BooleanSetting("Show Graph", true));
   private final BooleanSetting label = this.add("label", new BooleanSetting("Show \"FPS\"", true));
   private final BooleanSetting colorByFps = this.add("color-by-fps", new BooleanSetting("Color By FPS", false));
   private final ColorSetting textColor = this.add("text-color", new ColorSetting("Text Color", 0xFFE6E6E6));
   private final NumberSetting posX = this.add("x", new NumberSetting("Position X %", 50.0F, 0.0F, 100.0F).step(0.5F));
   private final NumberSetting posY = this.add("y", new NumberSetting("Position Y %", 3.0F, 0.0F, 100.0F).step(0.5F));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Scale", 1.0F, 0.5F, 2.5F).step(0.05F));
   private boolean dragging;
   private float dragDX;
   private float dragDY;
   private final float[] history = new float[SAMPLES];
   private int historyHead;
   private int historyCount;
   private long lastSample;

   public FpsCounterModule() {
      super("fps-counter", "FPS Counter", "Your frames per second on a card that matches the Spotify HUD. Drag it while this page is open.", ModuleCategory.HUD);
      this.textColor.visibleWhen(() -> !this.colorByFps.get());
      this.graph.visibleWhen(() -> this.style.is("Venti"));
   }

   public static FpsCounterModule get() {
      return Modules.get(FpsCounterModule.class);
   }

   public boolean hasWork(boolean editing) {
      Minecraft mc = Minecraft.getInstance();
      return this.isEnabled() && (editing || mc.level != null && !Mc.hudHidden());
   }

   public void render(boolean editing) {
      if (!this.hasWork(editing)) {
         this.dragging = false;
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      float s = ImGuiManager.getInstance().uiScale() * this.scale.get();
      int fps = Math.max(0, mc.getFps());
      this.sample(fps);
      if (this.style.is("Venti")) {
         this.renderVenti(fps, s, editing);
         return;
      }

      String text = this.label.get() ? fps + " FPS" : Integer.toString(fps);
      ImFont font = ImGuiManager.getInstance().hudTextFont();
      int px = Math.round(TEXT_PX * s);
      float textW = font != null ? font.calcTextSizeA(px, Float.MAX_VALUE, 0.0F, text).x : text.length() * px * 0.55F;
      float w = textW + PAD_X * 2.0F * s;
      float h = HEIGHT * s;
      float screenW = ImGui.getIO().getDisplaySizeX();
      float screenH = ImGui.getIO().getDisplaySizeY();
      float x = this.posX.get() / 100.0F * screenW - w * 0.5F;
      float y = this.posY.get() / 100.0F * screenH;
      x = Math.max(0.0F, Math.min(screenW - w, x));
      y = Math.max(0.0F, Math.min(screenH - h, y));
      if (editing) {
         this.drag(x, y, w, h, screenW, screenH);
      }

      ImDrawList dl = ImGui.getBackgroundDrawList();
      SpotifyHud spotify = SpotifyHud.get();
      int bg = spotify != null ? spotify.backgroundColor() : 0xFF161E1D;
      float opacity = spotify != null ? spotify.backgroundOpacity() : 0.85F;
      float r = Math.min(h * 0.5F, (spotify != null ? spotify.cornerRadius() : 8.0F) * s);
      if (spotify == null || spotify.shadow()) {
         float k = Math.max(1.0F, s);
         dl.addRectFilled(x - k, y - 0.5F * k, x + w + k, y + h + 1.5F * k, 0x2E000000, r + k);
         dl.addRectFilled(x - 2.0F * k, y + 0.5F * k, x + w + 2.0F * k, y + h + 3.5F * k, 0x17000000, r + 2.0F * k);
      }

      dl.addRectFilled(x, y, x + w, y + h, abgr(withAlpha(bg, opacity)), r);
      dl.addRect(x, y, x + w, y + h, editing && this.dragging ? 0xC0FFFFFF : 0x18FFFFFF, r, 0, 1.0F);
      int color = this.colorByFps.get() ? fpsColor(fps) : this.textColor.argb();
      float ty = y + (h - px) * 0.5F;
      if (font != null) {
         dl.addText(font, px, x + PAD_X * s, ty, abgr(color), text);
      } else {
         dl.addText(x + PAD_X * s, ty, abgr(color), text);
      }
   }

   private void sample(int fps) {
      long now = System.currentTimeMillis();
      if (now - this.lastSample >= 120L) {
         this.lastSample = now;
         this.history[this.historyHead] = fps;
         this.historyHead = (this.historyHead + 1) % SAMPLES;
         this.historyCount = Math.min(SAMPLES, this.historyCount + 1);
      }
   }

   private void renderVenti(int fps, float s, boolean editing) {
      ImFont font = ImGuiManager.getInstance().hudTextFont();
      String number = Integer.toString(fps);
      int numPx = Math.round(18.0F * s);
      int labPx = Math.round(10.5F * s);
      float numW = font != null ? font.calcTextSizeA(numPx, Float.MAX_VALUE, 0.0F, number).x : number.length() * numPx * 0.55F;
      float labW = !this.label.get() ? 0.0F : font != null ? font.calcTextSizeA(labPx, Float.MAX_VALUE, 0.0F, "FPS").x : 3 * labPx * 0.55F;
      boolean showGraph = this.graph.get();
      float graphW = showGraph ? 38.0F * s : 0.0F;
      float h = 30.0F * s;
      float dot = 3.2F * s;
      float pad = 11.0F * s;
      float w = pad + dot * 2.0F + 8.0F * s + numW + (labW > 0.0F ? 4.0F * s + labW : 0.0F) + (showGraph ? 10.0F * s + graphW : 0.0F) + pad;
      float screenW = ImGui.getIO().getDisplaySizeX();
      float screenH = ImGui.getIO().getDisplaySizeY();
      float x = this.posX.get() / 100.0F * screenW - w * 0.5F;
      float y = this.posY.get() / 100.0F * screenH;
      x = Math.max(0.0F, Math.min(screenW - w, x));
      y = Math.max(0.0F, Math.min(screenH - h, y));
      if (editing) {
         this.drag(x, y, w, h, screenW, screenH);
      }

      HudModule hud = HudModule.get();
      int accent = HudChrome.abgr(hud != null ? hud.accentArgb() : HudModule.themeAccent());
      int accent2 = HudChrome.abgr(hud != null ? hud.accent2Argb() : HudModule.themeAccent2());
      float phase = hud != null && hud.wave() ? (float)(ImGui.getTime() * 0.22) : 0.0F;
      int fill = hud != null ? hud.fill() : HudChrome.abgr(0xE0140F22);
      boolean shadow = hud == null || hud.shadow();
      float r = h * 0.5F;
      ImDrawList dl = ImGui.getBackgroundDrawList();
      if (shadow) {
         float k = Math.max(1.0F, s);
         dl.addRectFilled(x - k, y - 0.5F * k, x + w + k, y + h + 1.5F * k, 0x2E000000, r + k);
         dl.addRectFilled(x - 2.0F * k, y + 0.5F * k, x + w + 2.0F * k, y + h + 3.5F * k, 0x17000000, r + 2.0F * k);
      }

      dl.addRectFilled(x, y, x + w, y + h, fill, r);
      int tone = HudChrome.wave(accent, accent2, phase);
      dl.addRect(x, y, x + w, y + h, editing && this.dragging ? 0xC0FFFFFF : HudChrome.scaleAlpha(tone, 0.32F), r, 0, 1.0F);
      int fpsTone = this.colorByFps.get() ? HudChrome.abgr(fpsColor(fps)) : tone;
      float cx = x + pad + dot;
      float cy = y + h * 0.5F;
      float pulse = 0.5F + 0.5F * (float)Math.sin(ImGui.getTime() * 2.4);
      dl.addCircleFilled(cx, cy, dot * (2.0F + 0.5F * pulse), HudChrome.scaleAlpha(fpsTone, 0.12F + 0.08F * pulse), 20);
      dl.addCircleFilled(cx, cy, dot, fpsTone, 20);
      float tx = cx + dot + 8.0F * s;
      int numColor = this.colorByFps.get() ? HudChrome.abgr(fpsColor(fps)) : HudChrome.abgr(this.textColor.argb() | 0xFF000000);
      float numY = y + (h - numPx) * 0.5F;
      if (font != null) {
         dl.addText(font, numPx, tx, numY, numColor, number);
      } else {
         dl.addText(tx, numY, numColor, number);
      }

      tx += numW;
      if (labW > 0.0F) {
         tx += 4.0F * s;
         float labY = numY + numPx - labPx - 1.5F * s;
         int labColor = HudChrome.scaleAlpha(HudChrome.lift(tone, 0.5F), 0.85F);
         if (font != null) {
            dl.addText(font, labPx, tx, labY, labColor, "FPS");
         } else {
            dl.addText(tx, labY, labColor, "FPS");
         }

         tx += labW;
      }

      if (showGraph) {
         tx += 10.0F * s;
         dl.addLine(tx - 5.0F * s, y + 8.0F * s, tx - 5.0F * s, y + h - 8.0F * s, HudChrome.scaleAlpha(tone, 0.22F), 1.0F);
         this.drawGraph(dl, tx, y + 8.0F * s, graphW, h - 16.0F * s, accent, accent2, s);
      }
   }

   private void drawGraph(ImDrawList dl, float gx, float gy, float gw, float gh, int accent, int accent2, float s) {
      int n = this.historyCount;
      if (n < 2) {
         return;
      }

      float min = Float.MAX_VALUE;
      float max = 0.0F;
      for (int i = 0; i < n; i++) {
         float v = this.history[(this.historyHead - n + i + SAMPLES) % SAMPLES];
         min = Math.min(min, v);
         max = Math.max(max, v);
      }

      float span = Math.max(10.0F, max - min);
      float base = min - span * 0.15F;
      span *= 1.3F;
      float step = gw / (SAMPLES - 1);
      float startX = gx + gw - step * (n - 1);
      float px = 0.0F;
      float py = 0.0F;
      for (int i = 0; i < n; i++) {
         float v = this.history[(this.historyHead - n + i + SAMPLES) % SAMPLES];
         float qx = startX + step * i;
         float qy = gy + gh - (v - base) / span * gh;
         float t = (qx - gx) / gw;
         int c = HudChrome.mix(accent, accent2, t);
         if (i > 0) {
            dl.addQuadFilled(px, py, qx, qy, qx, gy + gh, px, gy + gh, HudChrome.scaleAlpha(c, 0.14F));
            dl.addLine(px, py, qx, qy, c, Math.max(1.2F, 1.4F * s));
         }

         px = qx;
         py = qy;
      }

      dl.addCircleFilled(px, py, 2.2F * s, HudChrome.lift(accent2, 0.35F), 12);
   }

   private void drag(float x, float y, float w, float h, float screenW, float screenH) {
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      boolean over = mx >= x && mx <= x + w && my >= y && my <= y + h;
      boolean overUi = ImGui.isWindowHovered(1 | 2 | 4 | 8 | 32);
      if (this.dragging) {
         if (ImGui.isMouseDown(0)) {
            float nx = mx - this.dragDX;
            float ny = my - this.dragDY;
            this.posX.set((nx + w * 0.5F) / screenW * 100.0F);
            this.posY.set(Math.max(0.0F, ny) / screenH * 100.0F);
         } else {
            this.dragging = false;
            this.settings().save();
         }
      } else if (over && !overUi && ImGui.isMouseClicked(0)) {
         this.dragging = true;
         this.dragDX = mx - x;
         this.dragDY = my - y;
      }
   }

   private static int fpsColor(int fps) {
      if (fps >= 120) {
         return 0xFF5BE37D;
      } else if (fps >= 60) {
         return 0xFFE6E6E6;
      } else {
         return fps >= 30 ? 0xFFFFC14D : 0xFFFF5C5C;
      }
   }

   private static int withAlpha(int argb, float alpha) {
      return argb & 0xFFFFFF | Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24;
   }

   private static int abgr(int argb) {
      return argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16;
   }
}
