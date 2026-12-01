package dev.venti.modules.character.designs;

import dev.venti.modules.character.kit.Canvas;
import dev.venti.modules.character.kit.Decal;
import dev.venti.modules.character.kit.Paint2D;
import dev.venti.modules.character.kit.Shape;
import dev.venti.modules.character.kit.Shape2D;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** Small drawing helpers shared by the mascot-style designs (Tango, Bruno, Nova, Kiko). */
@Environment(EnvType.CLIENT)
final class Toon {
   private Toon() {
   }

   static float smooth(float e0, float e1, float x) {
      float t = Math.max(0.0F, Math.min(1.0F, (x - e0) / (e1 - e0)));
      return t * t * (3.0F - 2.0F * t);
   }

   /**
    * Where a head built in upright coordinates goes: scaled by {@code k} about (0, cy, 0), then moved so that point lands
    * on (0, ty, tz). The four-legged animals reuse their upright heads this way.
    */
   static final class Place {
      static final Place UPRIGHT = new Place(1.0F, 0.0F, 0.0F, 0.0F);
      final float k;
      final float cy;
      final float ty;
      final float tz;

      Place(float k, float cy, float ty, float tz) {
         this.k = k;
         this.cy = cy;
         this.ty = ty;
         this.tz = tz;
      }

      boolean moved() {
         return this != UPRIGHT;
      }

      float x(float x) {
         return this.moved() ? this.k * x : x;
      }

      float y(float y) {
         return this.moved() ? this.ty + this.k * (y - this.cy) : y;
      }

      float z(float z) {
         return this.moved() ? this.tz + this.k * z : z;
      }

      Shape apply(Shape s) {
         return this.moved() ? s.scale(this.k, 0.0F, this.cy, 0.0F).move(0.0F, this.ty - this.cy, this.tz) : s;
      }
   }

   /** A canvas laid on a front-facing plane: model x/y (in model pixels) map to canvas pixels at {@code ppu} per unit. */
   static final class Sheet {
      final Canvas c;
      final float cx;
      final float cy;
      final float ppu;

      Sheet(int width, int height, float cx, float cy, float ppu) {
         this.c = new Canvas(width, height);
         this.cx = cx;
         this.cy = cy;
         this.ppu = ppu;
      }

      float u(float x) {
         return this.c.width() * 0.5F + (x - this.cx) * this.ppu;
      }

      float v(float y) {
         return this.c.height() * 0.5F - (y - this.cy) * this.ppu;
      }

      float px(float units) {
         return units * this.ppu;
      }

      Decal front(float z) {
         return this.front(z, Place.UPRIGHT);
      }

      Decal front(float z, Place at) {
         float k = at.moved() ? at.k : 1.0F;
         return Decal.front(this.c, at.x(this.cx), at.y(this.cy), at.z(z), this.c.width() / this.ppu * k, this.c.height() / this.ppu * k);
      }

      /** Round cartoon eye at model (x, y) with radii in model units: dark rim, gradient iris, pupil and two catchlights. */
      void eye(float x, float y, float rx, float ry, int irisTop, int irisBottom, float pupilW, float pupilH, int rim) {
         float ex = this.u(x);
         float ey = this.v(y);
         float w = this.px(rx);
         float h = this.px(ry);
         this.c.fill(Shape2D.ellipse(ex, ey, w + 3.0F, h + 3.0F), rim, 1.5F);
         this.c.fill(Shape2D.ellipse(ex, ey, w, h), Paint2D.linear(ex, ey - h, ex, ey + h, irisTop, irisBottom), 1.0F);
         this.c.fill(Shape2D.ellipse(ex, ey + h * 0.08F, w * pupilW, h * pupilH), rim, 1.5F);
         this.c.fill(Shape2D.ellipse(ex - w * 0.3F, ey - h * 0.35F, w * 0.3F, h * 0.26F), -1, 1.0F);
         this.c.fill(Shape2D.circle(ex + w * 0.32F, ey + h * 0.38F, Math.max(1.5F, w * 0.12F)), 0xDDFFFFFF, 1.0F);
      }

      /** A curve through three model points with the given widths (model units). */
      void curve(float ax, float ay, float bx, float by, float cx2, float cy2, float wa, float wb, int argb) {
         this.c.fill(Shape2D.curve(this.u(ax), this.v(ay), this.u(bx), this.v(by), this.u(cx2), this.v(cy2), this.px(wa), this.px(wb)), argb, 1.0F);
      }

      void ellipse(float x, float y, float rx, float ry, int argb, float feather) {
         this.c.fill(Shape2D.ellipse(this.u(x), this.v(y), this.px(rx), this.px(ry)), argb, feather);
      }
   }
}
