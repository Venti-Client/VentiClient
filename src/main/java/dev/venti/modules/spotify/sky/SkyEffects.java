package dev.venti.modules.spotify.sky;

import dev.venti.modules.spotify.SpotifyHud;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;

/**
 * Cuts the sky lyric image into pieces (letters, words or rows) and works out where each one sits right now for the
 * chosen Sky Effect. Everything is a function of real time and the song timing, never of frame steps, so it moves
 * the same at any frame rate. Only placement changes: the text, the rows and the sung highlight stay as they are.
 */
@Environment(EnvType.CLIENT)
final class SkyEffects {
   private static final float NOT_SUNG = Float.NEGATIVE_INFINITY;
   /** Marks a word that was already sung before we started watching it, so it doesn't animate late. */
   private static final long LONG_AGO = 1L;

   private SkyEffects() {
   }

   /**
    * The pieces to draw for {@code shown}. {@code progress} is the highlight sweep (-1 = no highlight), {@code beat}
    * the line timing for word effects (-1 = none), {@code fresh} false for a line on its way out, and {@code time}
    * seconds of real time.
    */
   static List<SkyLyrics.Piece> pieces(
      SkyLyrics.Shown shown, float progress, float beat, boolean fresh, SpotifyHud.SkyEffect effect, float strength, float time
   ) {
      List<SkyLyrics.Piece> out = new ArrayList<>();
      switch (effect) {
         case SHAKE, WAVE -> letters(shown, progress, effect, strength, time, out);
         case PULSE, BOUNCE, WORD_SHAKE -> words(shown, progress, beat, fresh, effect, strength, out);
         case GLITCH -> glitch(shown, progress, strength, time, out);
         default -> {
            for (SkyLyrics.Row row : shown.rows) {
               out.add(new SkyLyrics.Piece(row.left(), row.right(), row.top(), row.bottom(), 0.0F, 0.0F, 1.0F, litX(shown, row, progress), 0));
            }
         }
      }

      return out;
   }

   /** Shake: each letter jitters on its own smooth random path. Wave: letters bob along a travelling sine. */
   private static void letters(SkyLyrics.Shown shown, float progress, SpotifyHud.SkyEffect effect, float strength, float time, List<SkyLyrics.Piece> out) {
      String text = shown.text;
      float em = shown.em;
      for (SkyLyrics.Row row : shown.rows) {
         float lit = litX(shown, row, progress);
         float[] edges = row.edges();
         int i = row.start();
         while (i < row.end()) {
            int next = Math.min(row.end(), i + Character.charCount(text.codePointAt(i)));
            float x0 = i == row.start() ? row.left() : edges[i - row.start()];
            float x1 = next >= row.end() ? row.right() : edges[next - row.start()];
            float dx = 0.0F;
            float dy;
            if (effect == SpotifyHud.SkyEffect.SHAKE) {
               float reach = 0.045F * em * strength;
               dx = noise(time * 13.0F, i * 2 + 1) * reach;
               dy = noise(time * 13.0F, i * 2 + 2) * reach;
            } else {
               dy = Mth.sin(time * 4.0F - i * 0.5F) * 0.1F * em * strength;
            }

            out.add(new SkyLyrics.Piece(x0, x1, row.top(), row.bottom(), dx, dy, 1.0F, lit, 0));
            i = next;
         }
      }
   }

   /** Pulse: a word swells briefly as it is reached. Bounce: a word hops up and lands with a small bounce. */
   private static void words(
      SkyLyrics.Shown shown, float progress, float beat, boolean fresh, SpotifyHud.SkyEffect effect, float strength, List<SkyLyrics.Piece> out
   ) {
      String text = shown.text;
      float em = shown.em;
      List<List<SkyLines.Span>> rowUnits = new ArrayList<>();
      int count = 0;
      for (SkyLyrics.Row row : shown.rows) {
         List<SkyLines.Span> units = SkyLines.units(text, row.start(), row.end());
         rowUnits.add(units);
         count += units.size();
      }

      if (shown.reached == null || shown.reached.length != count) {
         shown.reached = new long[count];
      }

      long now = System.nanoTime();
      float sungChars = beat < 0.0F ? -1.0F : beat * text.length();
      int index = 0;
      for (int r = 0; r < shown.rows.length; r++) {
         SkyLyrics.Row row = shown.rows[r];
         List<SkyLines.Span> units = rowUnits.get(r);
         float lit = litX(shown, row, progress);
         float[] edges = row.edges();
         if (units.isEmpty()) {
            out.add(new SkyLyrics.Piece(row.left(), row.right(), row.top(), row.bottom(), 0.0F, 0.0F, 1.0F, lit, 0));
            continue;
         }

         // Pulse reflows the row: a word that grows pushes the words after it aside, keeping the row centred.
         int size = units.size();
         float[] scales = new float[size];
         float[] dys = new float[size];
         float[] dxs = new float[size];
         float[] from = new float[size];
         float[] to = new float[size];
         float grown = 0.0F;
         for (int j = 0; j < size; j++, index++) {
            SkyLines.Span unit = units.get(j);
            // the word with half of each neighbouring space; the outer words stop at their ink edge
            from[j] = j == 0 ? edges[unit.start() - row.start()] : (edges[units.get(j - 1).end() - row.start()] + edges[unit.start() - row.start()]) * 0.5F;
            to[j] = j == size - 1 ? edges[unit.end() - row.start()] : (edges[unit.end() - row.start()] + edges[units.get(j + 1).start() - row.start()]) * 0.5F;
            if (shown.reached[index] == 0L && sungChars >= unit.start()) {
               shown.reached[index] = fresh ? now : LONG_AGO;
            }

            float age = shown.reached[index] == 0L ? -1.0F : shown.reached[index] == LONG_AGO ? 99.0F : (now - shown.reached[index]) / 1.0E9F;
            scales[j] = 1.0F;
            if (age >= 0.0F) {
               if (effect == SpotifyHud.SkyEffect.PULSE) {
                  scales[j] = 1.0F + 0.22F * strength * swell(age);
               } else if (effect == SpotifyHud.SkyEffect.WORD_SHAKE) {
                  // a punchy burst: fast smooth noise, strongest when the word is reached, still after 0.35 s
                  float burst = burst(age) * em * strength;
                  dxs[j] = noise(age * 30.0F, index * 2 + 101) * 0.05F * burst;
                  dys[j] = noise(age * 30.0F, index * 2 + 102) * 0.13F * burst;
               } else {
                  dys[j] = -0.4F * em * strength * hop(age);
               }
            }

            grown += (scales[j] - 1.0F) * (to[j] - from[j]);
         }

         float before = -grown * row.anchor();
         for (int j = 0; j < size; j++) {
            float extra = (scales[j] - 1.0F) * (to[j] - from[j]);
            float dx = before + extra * 0.5F + dxs[j];
            before += extra;
            float x0 = j == 0 ? row.left() : from[j];
            float x1 = j == size - 1 ? row.right() : to[j];
            out.add(new SkyLyrics.Piece(x0, x1, row.top(), row.bottom(), dx, dys[j], scales[j], lit, 0, (from[j] + to[j]) * 0.5F));
         }
      }
   }

   /**
    * Glitch: now and then, for a fraction of a second, a horizontal strip of the text slides sideways and splits into
    * red and cyan copies. Which moments glitch, and how, is hashed from time windows.
    */
   private static void glitch(SkyLyrics.Shown shown, float progress, float strength, float time, List<SkyLyrics.Piece> out) {
      float em = shown.em;
      int window = (int)Math.floor(time / 0.16F);
      boolean active = strength > 0.0F && hash01(window, 11) < Math.min(0.6F, 0.12F * strength);
      float a = 0.0F;
      float b = 0.0F;
      float dx = 0.0F;
      float split = 0.0F;
      if (active) {
         float mid = 28.0F + hash01(window, 12) * Math.max(1.0F, shown.height - 56.0F);
         float half = em * (0.1F + 0.16F * hash01(window, 13));
         int flicker = (int)Math.floor(time / 0.04F);
         float side = hash01(window, 14) < 0.5F ? -1.0F : 1.0F;
         a = mid - half;
         b = mid + half;
         dx = side * em * (0.12F + 0.3F * hash01(flicker, 15)) * strength;
         split = 0.06F * em * strength;
      }

      for (SkyLyrics.Row row : shown.rows) {
         float lit = litX(shown, row, progress);
         if (!active || b <= row.top() || a >= row.bottom()) {
            out.add(new SkyLyrics.Piece(row.left(), row.right(), row.top(), row.bottom(), 0.0F, 0.0F, 1.0F, lit, 0));
            continue;
         }

         float stripTop = Math.max(a, row.top());
         float stripBottom = Math.min(b, row.bottom());
         out.add(new SkyLyrics.Piece(row.left(), row.right(), row.top(), stripTop, 0.0F, 0.0F, 1.0F, lit, 0));
         out.add(new SkyLyrics.Piece(row.left(), row.right(), stripTop, stripBottom, dx, 0.0F, 1.0F, lit, 0));
         out.add(new SkyLyrics.Piece(row.left(), row.right(), stripBottom, row.bottom(), 0.0F, 0.0F, 1.0F, lit, 0));
         out.add(new SkyLyrics.Piece(row.left(), row.right(), stripTop, stripBottom, dx - split, 0.0F, 1.0F, NOT_SUNG, 0xFF2A55));
         out.add(new SkyLyrics.Piece(row.left(), row.right(), stripTop, stripBottom, dx + split, 0.0F, 1.0F, NOT_SUNG, 0x22E6FF));
      }
   }

   /** The x (image pixels) the highlight reaches in {@code row}, the same letter-by-letter sweep as a single line. */
   static float litX(SkyLyrics.Shown shown, SkyLyrics.Row row, float progress) {
      int length = row.end() - row.start();
      if (progress < 0.0F || length <= 0) {
         return NOT_SUNG;
      }

      float chars = progress * shown.text.length();
      if (chars < row.start()) {
         return NOT_SUNG;
      }

      float local = Math.min(chars - row.start(), length);
      int whole = Math.min(length - 1, (int)local);
      float[] edges = row.edges();
      return Mth.lerp(local - whole, edges[whole], edges[whole + 1]);
   }

   /** 0 to 1 in 60 ms, then eases back to 0 over about half a second. */
   private static float swell(float age) {
      if (age < 0.06F) {
         float t = age / 0.06F;
         return t * t * (3.0F - 2.0F * t);
      }

      return (float)Math.exp(-(age - 0.06F) * 7.0F);
   }

   /** Up in 70 ms, falls to land at 0.27 s, then a few shrinking bounces. */
   private static float hop(float age) {
      if (age < 0.07F) {
         float t = age / 0.07F;
         return t * t * (3.0F - 2.0F * t);
      }

      float after = age - 0.07F;
      if (after > 1.5F) {
         return 0.0F;
      }

      return Math.abs(Mth.cos(after * 7.85F)) * (float)Math.exp(-after * 5.0F);
   }

   /** 1 when a word is reached, easing to 0 (still) by 0.35 s. */
   private static float burst(float age) {
      if (age >= 0.35F) {
         return 0.0F;
      }

      float rest = 1.0F - age / 0.35F;
      return rest * rest;
   }

   /** Smooth value noise in -1..1: random values at whole steps of {@code t}, eased between. */
   private static float noise(float t, int seed) {
      int step = (int)Math.floor(t);
      float f = t - step;
      float a = hash01(step, seed) * 2.0F - 1.0F;
      float b = hash01(step + 1, seed) * 2.0F - 1.0F;
      return a + (b - a) * (f * f * (3.0F - 2.0F * f));
   }

   private static float hash01(int a, int b) {
      int h = a * 0x27D4EB2D ^ b * 0x165667B1;
      h ^= h >>> 15;
      h *= 0x85EBCA6B;
      h ^= h >>> 13;
      h *= 0xC2B2AE35;
      h ^= h >>> 16;
      return (h >>> 8) / 16777216.0F;
   }
}
