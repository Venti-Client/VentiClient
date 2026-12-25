package dev.venti.modules.visualiser;

import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImDrawFlags;

public final class BassVisualiser {
   private BassVisualiser() {
   }

   public static void drawMediaHud(ImDrawList dl, BassFeed.Source source, float x, float y, float w, float h, float radius, float s, int accentArgb) {
      if (BassVisualiserModule.wantsMediaHud()) {
         draw(dl, source, x, y, w, h, radius, s, accentArgb);
      }
   }

   public static void drawYoutube(ImDrawList dl, float x, float y, float w, float h, float radius, float s, int accentArgb) {
      if (BassVisualiserModule.wantsYoutube()) {
         draw(dl, BassFeed.Source.YOUTUBE, x, y, w, h, radius, s, accentArgb);
      }
   }

   private static void draw(ImDrawList dl, BassFeed.Source source, float x, float y, float w, float h, float radius, float s, int accentArgb) {
      BassVisualiserModule module = BassVisualiserModule.active();
      if (module == null) {
         return;
      }

      float dt = Math.max(ImGui.getIO().getDeltaTime(), 0.001F);
      BassFeed.Channel channel = BassFeed.frame(source, module.sensitivity(), ImGui.getFrameCount(), dt);
      int argb = module.color(accentArgb);
      switch (module.placement()) {
         case "Above" -> strip(dl, module, channel, x + radius * 0.5F, y - 4.0F * s, w - radius, module.height() * s, s, argb, 1.0F, false);
         case "Around" -> around(dl, module, channel, x, y, w, h, radius, s, argb);
         default -> {
            float stripH = Math.min(h * 0.55F, module.height() * s);
            dl.pushClipRect(x, y, x + w, y + h, true);
            strip(dl, module, channel, x + 6.0F * s, y + h - 3.0F * s, w - 12.0F * s, stripH, s, argb, 0.55F, true);
            dl.popClipRect();
         }
      }
   }

   private static float value(BassVisualiserModule module, BassFeed.Channel channel, float t) {
      if (module.mirrored()) {
         return channel.sample(Math.abs(t - 0.5F) * 2.0F);
      }

      return channel.sample(t);
   }

   private static float lineValue(BassVisualiserModule module, BassFeed.Channel channel, float t, int i) {
      float base = value(module, channel, t);
      float loud = channel.loud * module.scream();
      if (loud <= 0.001F) {
         return base;
      }

      float extra = 0.0F;
      for (int k = 0; k < 3; k++) {
         float center = 0.5F + 0.38F * (float)Math.sin(channel.time * (0.23F + k * 0.11F) + k * 2.1F);
         float width = 0.09F + 0.04F * k;
         float d = (t - center) / width;
         float band = channel.detail[14 + k * 5];
         extra += (float)Math.exp(-d * d) * (0.5F + band * 0.5F);
      }

      return Math.min(1.3F, base + extra * loud * 0.35F);
   }

   private static void strip(ImDrawList dl, BassVisualiserModule module, BassFeed.Channel channel, float x, float base, float w, float maxH, float s, int argb, float alphaScale, boolean inside) {
      if (module.line()) {
         int points = Math.max(24, Math.round(w / (3.0F * s)));
         for (int i = 0; i <= points; i++) {
            float t = i / (float)points;
            float v = lineValue(module, channel, t, i);
            dl.pathLineTo(x + w * t, base - 1.0F * s - v * maxH);
         }

         dl.pathStroke(abgr(argb, 0.95F * alphaScale + 0.05F), 0, module.thickness() * s);
         return;
      }

      int count = module.barCount();
      float slot = w / count;
      float bw = Math.max(1.0F, slot * 0.62F);
      for (int i = 0; i < count; i++) {
         float t = (i + 0.5F) / count;
         float v = value(module, channel, t);
         float bh = Math.max(2.0F * s, v * maxH);
         float bx = x + slot * i + (slot - bw) * 0.5F;
         float alpha = (0.35F + v * 0.65F) * alphaScale;
         dl.addRectFilled(bx, base - bh, bx + bw, base, abgr(argb, alpha), Math.min(bw * 0.5F, 2.0F * s));
      }
   }

   private static void around(ImDrawList dl, BassVisualiserModule module, BassFeed.Channel channel, float x, float y, float w, float h, float radius, float s, int argb) {
      float inset = module.line() ? module.thickness() * s * 0.5F : 0.0F;
      float maxH = module.height() * s * 0.6F;
      Ring ring = new Ring(x + inset, y + inset, w - inset * 2.0F, h - inset * 2.0F, Math.max(0.0F, radius - inset));
      if (module.line()) {
         int points = Math.max(64, Math.round(ring.length / (3.0F * s)));
         for (int i = 0; i < points; i++) {
            float d = i / (float)points * ring.length;
            float[] p = ring.at(d);
            float v = lineValue(module, channel, ring.mirrorT(d), i);
            dl.pathLineTo(p[0] + p[2] * v * maxH, p[1] + p[3] * v * maxH);
         }

         dl.pathStroke(abgr(argb, 1.0F), ImDrawFlags.Closed, module.thickness() * s);
         return;
      }

      int count = module.barCount() * 3;
      float bw = Math.max(1.0F, ring.length / count * 0.55F);
      for (int i = 0; i < count; i++) {
         float d = (i + 0.5F) / count * ring.length;
         float[] p = ring.at(d);
         float v = value(module, channel, ring.mirrorT(d));
         float len = Math.max(2.0F * s, v * maxH);
         dl.addLine(p[0], p[1], p[0] + p[2] * len, p[1] + p[3] * len, abgr(argb, 0.35F + v * 0.65F), bw);
      }
   }

   private static final class Ring {
      final float x0;
      final float y0;
      final float w;
      final float h;
      final float r;
      final float sw;
      final float sh;
      final float arc;
      final float length;

      Ring(float x0, float y0, float w, float h, float r) {
         this.x0 = x0;
         this.y0 = y0;
         this.w = w;
         this.h = h;
         this.r = Math.min(r, Math.min(w, h) * 0.5F);
         this.sw = w - this.r * 2.0F;
         this.sh = h - this.r * 2.0F;
         this.arc = (float)(Math.PI * 0.5 * this.r);
         this.length = 2.0F * (this.sw + this.sh) + 4.0F * this.arc;
      }

      float mirrorT(float d) {
         float fromTop = d - this.sw * 0.5F;
         if (fromTop < 0.0F) {
            fromTop += this.length;
         }

         float half = this.length * 0.5F;
         float distance = fromTop > half ? this.length - fromTop : fromTop;
         return 0.5F - distance / half * 0.5F;
      }

      float[] at(float d) {
         float r = this.r;
         float left = this.x0;
         float top = this.y0;
         float right = this.x0 + this.w;
         float bottom = this.y0 + this.h;
         if (d < this.sw) {
            return new float[]{left + r + d, top, 0.0F, -1.0F};
         }

         d -= this.sw;
         if (d < this.arc) {
            return this.corner(right - r, top + r, -90.0 + d / this.arc * 90.0);
         }

         d -= this.arc;
         if (d < this.sh) {
            return new float[]{right, top + r + d, 1.0F, 0.0F};
         }

         d -= this.sh;
         if (d < this.arc) {
            return this.corner(right - r, bottom - r, d / this.arc * 90.0);
         }

         d -= this.arc;
         if (d < this.sw) {
            return new float[]{right - r - d, bottom, 0.0F, 1.0F};
         }

         d -= this.sw;
         if (d < this.arc) {
            return this.corner(left + r, bottom - r, 90.0 + d / this.arc * 90.0);
         }

         d -= this.arc;
         if (d < this.sh) {
            return new float[]{left, bottom - r - d, -1.0F, 0.0F};
         }

         d -= this.sh;
         return this.corner(left + r, top + r, 180.0 + Math.min(1.0F, d / Math.max(0.001F, this.arc)) * 90.0);
      }

      private float[] corner(float cx, float cy, double degrees) {
         double a = Math.toRadians(degrees);
         float nx = (float)Math.cos(a);
         float ny = (float)Math.sin(a);
         return new float[]{cx + nx * this.r, cy + ny * this.r, nx, ny};
      }
   }

   private static int abgr(int argb, float alpha) {
      int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, alpha)));
      int r = (argb >> 16) & 0xFF;
      int g = (argb >> 8) & 0xFF;
      int b = argb & 0xFF;
      return a << 24 | b << 16 | g << 8 | r;
   }
}
