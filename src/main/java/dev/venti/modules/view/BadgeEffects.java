package dev.venti.modules.view;

import dev.venti.gui.image.PictureFrames;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
final class BadgeEffects {
   private BadgeEffects() {
   }

   record Result(PictureFrames.Frame frame, int pad, int imageW, int imageH) {
   }

   static Result apply(PictureFrames.Frame frame, String effect, int color, int effectSide) {
      if (NametagBadges.NONE.equals(effect)) {
         return new Result(frame, 0, frame.width(), frame.height());
      }

      int side = Math.max(frame.width(), frame.height());
      int factor = Math.max(1, (effectSide + side - 1) / side);
      PictureFrames.Frame up = factor > 1 ? PictureFrames.nearest(frame, frame.width() * factor, frame.height() * factor) : frame;
      int upSide = side * factor;
      boolean glow = NametagBadges.GLOW.equals(effect);
      int radius = glow ? Math.max(3, Math.round(upSide * 0.1F)) : Math.max(2, Math.round(upSide / 22.0F));
      int pad = glow ? radius * 2 : radius;
      int w = up.width() + pad * 2;
      int h = up.height() + pad * 2;
      int[] src = new int[w * h];
      for (int y = 0; y < up.height(); y++) {
         System.arraycopy(up.argb(), y * up.width(), src, (y + pad) * w + pad, up.width());
      }

      int[] mask = new int[w * h];
      for (int i = 0; i < mask.length; i++) {
         mask[i] = src[i] >>> 24;
      }

      int[] halo = glow ? blur(mask, w, h, radius) : dilate(mask, w, h, radius);
      int rgb = color & 0xFFFFFF;
      int[] out = new int[w * h];
      for (int i = 0; i < out.length; i++) {
         int a = glow ? Math.min(255, Math.round(halo[i] * 2.4F)) : halo[i];
         out[i] = over(src[i], a << 24 | rgb);
      }

      return new Result(new PictureFrames.Frame(out, w, h, frame.delayMs()), pad, up.width(), up.height());
   }

   private static int over(int top, int bottom) {
      int ta = top >>> 24;
      if (ta == 255) {
         return top;
      }

      int ba = bottom >>> 24;
      if (ta == 0) {
         return bottom;
      }

      float fa = ta / 255.0F;
      float fb = ba / 255.0F * (1.0F - fa);
      float oa = fa + fb;
      if (oa <= 0.0F) {
         return 0;
      }

      int r = Math.round(((top >> 16 & 0xFF) * fa + (bottom >> 16 & 0xFF) * fb) / oa);
      int g = Math.round(((top >> 8 & 0xFF) * fa + (bottom >> 8 & 0xFF) * fb) / oa);
      int b = Math.round(((top & 0xFF) * fa + (bottom & 0xFF) * fb) / oa);
      return Math.round(oa * 255.0F) << 24 | r << 16 | g << 8 | b;
   }

   private static int[] dilate(int[] mask, int w, int h, int r) {
      int[] out = new int[w * h];
      int r2 = r * r + r;
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int best = 0;
            for (int dy = -r; dy <= r && best < 255; dy++) {
               int yy = y + dy;
               if (yy < 0 || yy >= h) {
                  continue;
               }

               for (int dx = -r; dx <= r; dx++) {
                  int xx = x + dx;
                  if (xx >= 0 && xx < w && dx * dx + dy * dy <= r2) {
                     int a = mask[yy * w + xx];
                     if (a > best) {
                        best = a;
                     }
                  }
               }
            }

            out[y * w + x] = best >= 128 ? 255 : best * 2;
         }
      }

      return out;
   }

   private static int[] blur(int[] mask, int w, int h, int r) {
      int[] a = mask.clone();
      int[] b = new int[w * h];
      for (int pass = 0; pass < 3; pass++) {
         for (int y = 0; y < h; y++) {
            int sum = 0;
            for (int x = -r; x <= r; x++) {
               sum += a[y * w + Math.max(0, Math.min(w - 1, x))];
            }

            for (int x = 0; x < w; x++) {
               b[y * w + x] = sum / (r * 2 + 1);
               sum += a[y * w + Math.min(w - 1, x + r + 1)] - a[y * w + Math.max(0, x - r)];
            }
         }

         for (int x = 0; x < w; x++) {
            int sum = 0;
            for (int y = -r; y <= r; y++) {
               sum += b[Math.max(0, Math.min(h - 1, y)) * w + x];
            }

            for (int y = 0; y < h; y++) {
               a[y * w + x] = sum / (r * 2 + 1);
               sum += b[Math.min(h - 1, y + r + 1) * w + x] - b[Math.max(0, y - r) * w + x];
            }
         }
      }

      return a;
   }
}
