package dev.venti.modules.spotify.sky;

import dev.venti.compat.Mc;
import dev.venti.modules.spotify.SpotifyHud;
import dev.venti.modules.spotify.spotify.Lyrics;
import dev.venti.modules.spotify.spotify.NowPlaying;
import dev.venti.modules.spotify.spotify.SyncedLyrics;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Environment(EnvType.CLIENT)
public final class SkyLyrics {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final SkyLyrics INSTANCE = new SkyLyrics();
   private static final String FONT = "/assets/venti/fonts/manrope-bold.ttf";
   private static final long LEAD_MS = 200L;
   private static final float LINE_DEGREES = 7.0F;
   private static final float TITLE_DEGREES = 4.0F;
   private static final float TITLE_GAP_DEGREES = 0.6F;
   private static final float MAX_WIDTH_DEGREES = 140.0F;
   private static final float RISE_DEGREES = 1.6F;
   private static final float FADE_RATE = 2.6F;
   private static final float FOLLOW_RATE = 2.2F;
   private static final float LINE_PX = 96.0F;
   private static final float TITLE_PX = 64.0F;
   private static final float GLOW_ALPHA = 0.8F;
   private static final int PAD = 28;
   private static final int MAX_TEXTURE = 4096;
   private static final int BLUR = 10;
   private static final int SEGMENTS = 32;
   private static final int FALLBACK_GLOW = 9063935;
   private static final float EMOJI_SCALE = 1.0F;
   private static final float EMOJI_GAP_DEGREES = 0.8F;
   private static final long EMOJI_COOLDOWN_NS = 5000000000L;
   private static final float WORD_EMOJI_EM = 1.6F;
   private static final float BEHIND_SCALE = 2.8F;
   private static final float BEHIND_ALPHA = 0.32F;
   private static final float PEEP_IN_SECONDS = 5.0F;
   private static final float PEEP_OUT_SECONDS = 1.8F;
   private static final float PEEP_KEEP_SECONDS = 30.0F;
   private static final double PEEP_CLOCK_WRAP = 21600.0;
   private static final int PEEP_LINE = -24876;
   private static final int PEEP_TITLE = -34104;
   private static final int PEEP_GLOW = 16723349;
   private final ExecutorService raster = Executors.newSingleThreadExecutor(task -> {
      Thread thread = new Thread(task, "Venti Sky Lyrics");
      thread.setDaemon(true);
      return thread;
   });
   private final SkyLyrics.Slot line = new SkyLyrics.Slot(7.0F, 96.0F);
   private final SkyLyrics.Slot title = new SkyLyrics.Slot(4.0F, 64.0F);
   private SkyCanvas canvas;
   private Font font;
   private boolean fontMissing;
   private boolean failed;
   private final Map<SkyEmoji, SkyTexture> emojiTextures = new EnumMap<>(SkyEmoji.class);
   private final Set<SkyEmoji> uploadedEmojis = ConcurrentHashMap.newKeySet();
   private float viewU = Float.NaN;
   private long lastFrame;
   private long lastEmojiAt;
   private boolean emojiRight = true;
   private float emojiScale = 1.0F;
   private float glowAlpha = 0.8F;
   private int sungColor;
   private int sungGlow;
   private int serial;
   private float titleLift;

   private SkyLyrics() {
   }

   public static void render() {
      INSTANCE.draw();
   }

   /** The glowing text image the sky uses, for drawing the same look on screen. Pixels are ARGB; safe off the render thread. */
   public record TextImage(int width, int height, int[] fill, int[] glow, float[] edges) {
   }

   public static TextImage rasterizeText(String text, float pixels) {
      SkyLyrics.Raster made = INSTANCE.rasterize(0, text, pixels, null, 1.0F, null);
      return new TextImage(made.width(), made.height(), made.fill(), made.glow(), made.edges());
   }

   /**
    * How far through the current line the singing is, 0 to 1, or -1 when there is no synced line. Lyrics only time
    * whole lines, so the sweep is paced by letter count and always finishes before the next line starts.
    */
   public static float lineProgress(SpotifyHud module, NowPlaying track) {
      if (track == null || !track.playing()) {
         return -1.0F;
      }

      Lyrics lyrics = module.lyricsFor(track);
      if (lyrics == null || lyrics.status() != Lyrics.Status.SYNCED) {
         return -1.0F;
      }

      SyncedLyrics synced = lyrics.synced();
      long at = track.positionAt(System.currentTimeMillis()) + 200L;
      int index = synced.indexAt(at);
      if (index < 0) {
         return -1.0F;
      }

      int first = synced.firstWithTimeOf(index);
      int last = synced.lastWithTimeOf(index);
      long start = synced.line(first).timeMs();
      long next = last + 1 < synced.size() ? synced.line(last + 1).timeMs() : start + 6000L;
      int letters = 0;
      for (int i = first; i <= last; i++) {
         letters += synced.line(i).text().strip().length();
      }

      float sweep = Math.min(Math.max(800.0F, letters * 95.0F), Math.max(300.0F, (next - start) * 0.92F));
      return Mth.clamp((at - start) / sweep, 0.0F, 1.0F);
   }

   /** The x (in image pixels) the sung part reaches, sweeping letter by letter through the measured edges. */
   public static float litX(float[] edges, float progress) {
      if (edges == null || edges.length < 2) {
         return 0.0F;
      }

      float chars = progress * (edges.length - 1);
      int whole = Math.min(edges.length - 2, (int)chars);
      return Mth.lerp(chars - whole, edges[whole], edges[whole + 1]);
   }

   /** The synced lyric line playing right now, or "" between lines. */
   public static String lineNow(SpotifyHud module, NowPlaying track) {
      return currentLine(module, track);
   }

   private void draw() {
      if (!this.failed) {
         long now = System.nanoTime();
         float dt = this.lastFrame == 0L ? 0.0F : Math.min((float)(now - this.lastFrame) / 1.0E9F, 0.1F);
         this.lastFrame = now;
         SpotifyHud module = SpotifyHud.active();
         boolean on = module != null && module.skyLyrics();
         if (on || !this.line.idle() || !this.title.idle()) {
            try {
               if (this.canvas == null) {
                  this.canvas = new SkyCanvas();
               }

               Camera camera = Mc.camera();
               float target = Mth.positiveModulo(camera.yRot() / 360.0F + 0.25F, 1.0F);
               this.viewU = Float.isNaN(this.viewU) ? target : wrap(this.viewU + wrapDelta(target - this.viewU) * Math.min(1.0F, dt * 2.2F));
               NowPlaying track = on ? module.nowPlaying() : null;
               boolean playing = track != null && track.playing();
               this.line
                  .want(
                     on ? currentLine(module, track) : "",
                     on && module.skyEmojis() ? module.skyEmojiStyle() : null,
                     on ? module.skyEmojiSize() : 1.0F,
                     on ? SkyLyrics.Layout.of(module) : SkyLyrics.Layout.SINGLE
                  );
               this.title.want(on && playing && module.skyTitle() ? track.title().strip() : "", null, 1.0F, SkyLyrics.Layout.SINGLE);
               this.line.step(dt, this.viewU);
               this.title.step(dt, this.viewU);
               if (this.line.idle() && this.title.idle()) {
                  return;
               }

               boolean follow = !on || module.skyFollow();
               float size = on ? module.skySize() : 1.0F;
               float titleSize = on ? module.skyTitleSize() : 1.0F;
               this.emojiScale = on ? module.skyEmojiSize() : 1.0F;
               this.glowAlpha = on ? module.skyGlow() : 0.8F;
               float height = on ? module.skyHeight() : 28.0F;
               float opacity = on ? module.skyOpacity() : 0.9F;
               int lineColor = on ? module.skyTextColor() : -1;
               int titleColor = on ? module.skyTitleColor() : -1;
               int glow = on ? module.skyGlowColor() : 9063935;

               this.sungColor = on ? module.sungWordColor() : lineColor;
               this.sungGlow = on ? module.sungWordGlow() : glow;
               float progress = on && module.wordHighlight() ? lineProgress(module, track) : -1.0F;
               SpotifyHud.SkyEffect effect = on ? module.skyEffect() : SpotifyHud.SkyEffect.NONE;
               float strength = on ? module.skyEffectStrength() : 0.0F;
               float beat = effect != SpotifyHud.SkyEffect.NONE ? lineProgress(module, track) : -1.0F;
               this.drawSlot(this.line, follow, height, size, lineColor, glow, progress, beat, effect, strength);
               // lift the song title clear of a taller multi-row block, easing so it doesn't jump between lines
               float lift = this.line.current != null ? (this.line.current.heightScale - 1.0F) * 0.5F * 7.0F * size : 0.0F;
               this.titleLift = this.titleLift + (lift - this.titleLift) * Math.min(1.0F, dt * 4.0F);
               if (Math.abs(this.titleLift - lift) < 1.0E-4F) {
                  this.titleLift = lift;
               }

               this.drawSlot(
                  this.title,
                  follow,
                  titleElevation(height, size, titleSize) + this.titleLift,
                  titleSize,
                  titleColor,
                  glow,
                  -1.0F,
                  -1.0F,
                  SpotifyHud.SkyEffect.NONE,
                  0.0F
               );
               this.canvas.flush(opacity);
            } catch (RuntimeException var21) {
               this.failed = true;
               if (this.canvas != null) {
                  this.canvas.clear();
               }

               this.line.close();
               this.title.close();
               LOGGER.error("[Venti] Sky lyrics stopped drawing", var21);
            }
         }
      }
   }

   private static float titleElevation(float height, float size, float titleSize) {
      return height + (7.0F * size + 4.0F * titleSize) * 0.5F + 0.6F * Math.max(size, titleSize);
   }

   /**
    * {@code progress} is how far the current line is sung (the line leaving counts as fully sung); -1 turns highlighting
    * off. {@code beat} is the same timing for the effects, kept even when highlighting is off; -1 when there is none.
    */
   private void drawSlot(
      SkyLyrics.Slot slot,
      boolean follow,
      float elevation,
      float size,
      int color,
      int glow,
      float progress,
      float beat,
      SpotifyHud.SkyEffect effect,
      float strength
   ) {
      SkyLyrics.Shown leaving = slot.leaving;
      SkyLyrics.Shown current = slot.current;
      if (leaving != null) {
         this.drawShown(
            leaving,
            follow,
            elevation + (1.0F - leaving.alpha) * 1.6F * size,
            slot.degrees * size,
            color,
            glow,
            progress < 0.0F ? -1.0F : 1.0F,
            beat < 0.0F ? -1.0F : 1.0F,
            false,
            effect,
            strength
         );
      }

      if (current != null) {
         float settle = 1.0F - current.alpha;
         boolean now = current.text.equals(slot.wanted);
         float lit = progress >= 0.0F && now ? progress : -1.0F;
         this.drawShown(
            current, follow, elevation - settle * settle * 1.6F * size, slot.degrees * size, color, glow, lit, now ? beat : -1.0F, true, effect, strength
         );
      }
   }

   private void drawShown(
      SkyLyrics.Shown shown,
      boolean follow,
      float elevation,
      float degrees,
      int color,
      int glow,
      float progress,
      float beat,
      boolean fresh,
      SpotifyHud.SkyEffect effect,
      float strength
   ) {
      float alpha = Mth.clamp(shown.alpha, 0.0F, 1.0F);
      if (!(alpha <= 0.003F)) {
         float tall = degrees * shown.heightScale;
         float wide = tall * shown.aspect;
         if (wide > 140.0F) {
            tall = tall * (140.0F / wide);
            wide = 140.0F;
         }

         float rowTall = tall / shown.heightScale;

         float e = elevation * (float) (Math.PI / 180.0);
         float centre = 0.72F - e / (float) (Math.PI / 3);
         float halfY = tall * (float) (Math.PI / 180.0) / (float) (Math.PI / 3) * 0.5F;
         float halfU = wide / (360.0F * Math.max(0.2F, Mth.cos(e))) * 0.5F;
         SpotifyHud module = SpotifyHud.active();
         float u = (follow ? this.viewU : shown.u) + (module != null ? module.skyOffset() / 360.0F : 0.0F);
         float top = centre - halfY;
         float bottom = centre + halfY;
         float pop = !(shown.alpha >= 1.0F) && shown == this.line.current ? backOut(alpha) : alpha;
         float time = (float)(System.nanoTime() % 3600000000000L) / 1.0E9F;
         if (shown.emoji != null && shown.style == SpotifyHud.SkyEmojiStyle.BEHIND) {
            float sizeH = rowTall * 2.8F * this.emojiScale * pop * (float) (Math.PI / 180.0) / (float) (Math.PI / 3);
            this.canvas
               .sprite(
                  shown.emoji, u, centre, sizeH, sizeH, Mth.sin(time * 0.9F + shown.phase) * 0.05F, withAlpha(16777215, alpha * 0.32F), false
               );
         }

         int sungColor = this.sungColor;
         int sungGlow = this.sungGlow;
         if (effect == SpotifyHud.SkyEffect.NONE && shown.rows.length == 1) {
            float lit = progress < 0.0F ? 0.0F : litX(shown.edges, progress) / Math.max(1, shown.width);
            if (this.glowAlpha > 0.0F) {
               this.canvas.bandSlice(shown.glow, u - halfU, u + halfU, top, bottom, lit, 1.0F, withAlpha(glow, alpha * this.glowAlpha), true, 32);
               this.canvas.bandSlice(shown.glow, u - halfU, u + halfU, top, bottom, 0.0F, lit, withAlpha(sungGlow, alpha * this.glowAlpha), true, 32);
            }

            this.canvas.bandSlice(shown.fill, u - halfU, u + halfU, top, bottom, lit, 1.0F, withAlpha(color, alpha * (color >>> 24) / 255.0F), false, 32);
            this.canvas
               .bandSlice(shown.fill, u - halfU, u + halfU, top, bottom, 0.0F, lit, withAlpha(sungColor, alpha * (sungColor >>> 24) / 255.0F), false, 32);
         } else {
            List<SkyLyrics.Piece> pieces = SkyEffects.pieces(shown, progress, beat, fresh, effect, strength, time);
            this.drawPieces(shown, pieces, u - halfU, u + halfU, top, bottom, alpha, color, glow, sungColor, sungGlow);
         }
         if (shown.emoji != null && shown.style != SpotifyHud.SkyEmojiStyle.BEHIND) {
            if (shown.style == SpotifyHud.SkyEmojiStyle.REPLACE_WORD) {
               float bob = Mth.sin(time * 2.2F + shown.phase) * rowTall * 0.03F * (float) (Math.PI / 180.0) / (float) (Math.PI / 3);
               float sizeH = shown.emojiSize * (bottom - top) * pop;
               this.canvas
                  .sprite(
                     shown.emoji,
                     u - halfU + shown.emojiX * halfU * 2.0F,
                     top + shown.emojiY * (bottom - top) - bob,
                     sizeH,
                     sizeH,
                     Mth.sin(time * 1.7F + shown.phase) * 0.06F,
                     withAlpha(16777215, alpha),
                     false
                  );
            } else {
               float emojiTall = rowTall * 1.0F * this.emojiScale;
               float emojiDegrees = emojiTall * pop;
               float offsetU = (emojiTall * 0.5F + 0.8F) / (360.0F * Math.max(0.2F, Mth.cos(e)));
               float bob = Mth.sin(time * 2.2F + shown.phase) * rowTall * 0.06F;
               float y = 0.72F - (elevation + bob) * (float) (Math.PI / 180.0) / (float) (Math.PI / 3);
               float sizeH = emojiDegrees * (float) (Math.PI / 180.0) / (float) (Math.PI / 3);
               float spin = Mth.sin(time * 1.7F + shown.phase) * 0.12F;
               this.canvas.sprite(shown.emoji, u + (shown.right ? 1.0F : -1.0F) * (halfU + offsetU), y, sizeH, sizeH, spin, withAlpha(16777215, alpha), false);
            }
         }
      }
   }

   /**
    * Draws the text as separately placed regions of its image: glow first, then fill, then the additive color-split
    * copies. Each region keeps the sung/unsung split at its own sung edge.
    */
   private void drawPieces(
      SkyLyrics.Shown shown,
      List<SkyLyrics.Piece> pieces,
      float u0,
      float u1,
      float top,
      float bottom,
      float alpha,
      int color,
      int glow,
      int sungColor,
      int sungGlow
   ) {
      if (this.glowAlpha > 0.0F) {
         int plainGlow = withAlpha(glow, alpha * this.glowAlpha);
         int litGlow = withAlpha(sungGlow, alpha * this.glowAlpha);
         for (SkyLyrics.Piece piece : pieces) {
            if (piece.tint() == 0) {
               this.drawPiece(shown, shown.glow, piece, u0, u1, top, bottom, Math.max(piece.x0(), piece.lit()), piece.x1(), plainGlow, true);
               this.drawPiece(shown, shown.glow, piece, u0, u1, top, bottom, piece.x0(), Math.min(piece.x1(), piece.lit()), litGlow, true);
            }
         }
      }

      int plainFill = withAlpha(color, alpha * (color >>> 24) / 255.0F);
      int litFill = withAlpha(sungColor, alpha * (sungColor >>> 24) / 255.0F);
      for (SkyLyrics.Piece piece : pieces) {
         if (piece.tint() == 0) {
            this.drawPiece(shown, shown.fill, piece, u0, u1, top, bottom, Math.max(piece.x0(), piece.lit()), piece.x1(), plainFill, false);
            this.drawPiece(shown, shown.fill, piece, u0, u1, top, bottom, piece.x0(), Math.min(piece.x1(), piece.lit()), litFill, false);
         }
      }

      for (SkyLyrics.Piece piece : pieces) {
         if (piece.tint() != 0) {
            this.drawPiece(shown, shown.fill, piece, u0, u1, top, bottom, piece.x0(), piece.x1(), withAlpha(piece.tint(), alpha * 0.6F), true);
         }
      }
   }

   /** One region of a piece, x from {@code from} to {@code to} in image pixels, moved and scaled as the piece says. */
   private void drawPiece(
      SkyLyrics.Shown shown,
      SkyTexture texture,
      SkyLyrics.Piece piece,
      float u0,
      float u1,
      float top,
      float bottom,
      float from,
      float to,
      int color,
      boolean additive
   ) {
      if (!(to <= from) && !(piece.y1() <= piece.y0())) {
         float w = Math.max(1, shown.width);
         float h = Math.max(1, shown.height);
         float s0 = from / w;
         float s1 = to / w;
         float t0 = piece.y0() / h;
         float t1 = piece.y1() / h;
         float pivotU = Mth.lerp(piece.pivot() / w, u0, u1);
         float pivotY = Mth.lerp((t0 + t1) * 0.5F, top, bottom);
         float k = piece.scale();
         float du = piece.dx() * (u1 - u0) / w;
         float dy = piece.dy() * (bottom - top) / h;
         int segments = Math.max(1, (int)Math.ceil(32.0F * (s1 - s0)));
         this.canvas
            .bandRegion(
               texture,
               pivotU + (u0 - pivotU) * k + du,
               pivotU + (u1 - pivotU) * k + du,
               pivotY + (top - pivotY) * k + dy,
               pivotY + (bottom - pivotY) * k + dy,
               s0,
               s1,
               t0,
               t1,
               color,
               additive,
               segments
            );
      }
   }

   private SkyLyrics.Shown show(SkyLyrics.Raster made, float u) {
      int id = this.serial++;
      SkyTexture fill = SkyTexture.upload("sky_lyrics_" + id, made.width(), made.height(), made.fill());
      SkyTexture glow = SkyTexture.upload("sky_lyrics_glow_" + id, made.width(), made.height(), made.glow());
      SkyLyrics.Shown shown = new SkyLyrics.Shown(fill, glow, (float)made.width() / made.height(), u);
      shown.text = made.text();
      shown.edges = made.edges();
      shown.width = made.width();
      shown.height = made.height();
      shown.rows = made.rows();
      shown.em = made.em();
      shown.heightScale = made.heightScale();
      SkyEmoji emoji = made.emoji();
      if (emoji == null) {
         return shown;
      } else {
         SkyTexture texture = this.emojiTextures.get(emoji);
         if (texture == null && made.emojiPixels() != null) {
            texture = SkyTexture.upload("sky_emoji_" + emoji.name().toLowerCase(Locale.ROOT), 256, 256, made.emojiPixels());
            this.emojiTextures.put(emoji, texture);
            this.uploadedEmojis.add(emoji);
         }

         if (texture == null) {
            return shown;
         } else {
            shown.emoji = texture;
            shown.style = made.style();
            shown.emojiX = made.emojiX();
            shown.emojiY = made.emojiY();
            shown.emojiSize = made.emojiSize();
            if (made.style() == SpotifyHud.SkyEmojiStyle.BESIDE) {
               shown.right = this.emojiRight;
               this.emojiRight = !this.emojiRight;
            }

            this.lastEmojiAt = System.nanoTime();
            return shown;
         }
      }
   }

   private static float backOut(float t) {
      float c = 1.70158F;
      float u = t - 1.0F;
      return 1.0F + (c + 1.0F) * u * u * u + c * u * u;
   }

   private static String currentLine(SpotifyHud module, NowPlaying track) {
      if (track != null && track.playing()) {
         Lyrics lyrics = module.lyricsFor(track);
         if (lyrics != null && lyrics.status() == Lyrics.Status.SYNCED) {
            SyncedLyrics synced = lyrics.synced();
            int index = synced.indexAt(track.positionAt(System.currentTimeMillis()) + 200L);
            if (index < 0) {
               return "";
            } else {
               StringBuilder text = new StringBuilder();

               for (int i = synced.firstWithTimeOf(index); i <= synced.lastWithTimeOf(index); i++) {
                  String part = synced.line(i).text().strip();
                  if (!part.isEmpty()) {
                     if (!text.isEmpty()) {
                        text.append("  ·  ");
                     }

                     text.append(part);
                  }
               }

               return text.toString();
            }
         } else {
            return "";
         }
      } else {
         return "";
      }
   }

   private SkyLyrics.Raster rasterize(int id, String text, float pixels, SpotifyHud.SkyEmojiStyle style, float emojiScale, SkyLyrics.Layout layout) {
      if (layout != null && layout.multi()) {
         SkyLyrics.Raster rows = this.rasterizeRows(id, text, pixels, style, layout);
         if (rows != null) {
            return rows;
         }
      }

      SkyEmoji.Match match = style != null ? SkyEmoji.match(text) : null;
      SkyEmoji emoji = match != null ? match.emoji() : null;
      int[] emojiPixels = emoji != null && !this.uploadedEmojis.contains(emoji) ? emoji.draw() : null;
      if (emojiPixels == null && emoji != null && !this.uploadedEmojis.contains(emoji)) {
         emoji = null;
      }

      boolean replace = emoji != null && style == SpotifyHud.SkyEmojiStyle.REPLACE_WORD;
      String before = replace ? text.substring(0, match.start()) : text;
      String after = replace ? text.substring(match.end()) : "";
      Font base = this.fontFor(text);
      BufferedImage probe = new BufferedImage(1, 1, 2);
      Graphics2D measure = probe.createGraphics();
      hints(measure);
      Font sized = base.deriveFont(pixels);
      FontMetrics metrics = measure.getFontMetrics(sized);
      float gap = replace ? pixels * 1.6F * emojiScale : 0.0F;
      int width = Math.max(1, metrics.stringWidth(before) + Math.round(gap) + metrics.stringWidth(after));
      if (width + 56 > 4096) {
         float shrink = 4040.0F / width;
         sized = base.deriveFont(pixels * shrink);
         metrics = measure.getFontMetrics(sized);
         gap *= shrink;
         width = Math.max(1, Math.min(4040, metrics.stringWidth(before) + Math.round(gap) + metrics.stringWidth(after)));
      }

      measure.dispose();
      int w = width + 56;
      int h = metrics.getAscent() + metrics.getDescent() + 56;
      int baseline = 28 + metrics.getAscent();
      int lead = metrics.stringWidth(before);
      BufferedImage image = new BufferedImage(w, h, 2);
      Graphics2D g = image.createGraphics();
      hints(g);
      g.setFont(sized);
      g.setColor(Color.WHITE);
      g.drawString(before, 28, baseline);
      if (!after.isEmpty()) {
         g.drawString(after, 28 + lead + Math.round(gap), baseline);
      }

      float[] edges = new float[text.length() + 1];
      for (int i = 0; i <= text.length(); i++) {
         if (i <= before.length()) {
            edges[i] = 28 + metrics.stringWidth(before.substring(0, i));
         } else if (i <= text.length() - after.length()) {
            float through = (float)(i - before.length()) / Math.max(1, text.length() - after.length() - before.length());
            edges[i] = 28 + lead + gap * through;
         } else {
            edges[i] = 28 + lead + gap + metrics.stringWidth(after.substring(0, i - (text.length() - after.length())));
         }
      }

      float capHeight = (float)sized.createGlyphVector(g.getFontRenderContext(), "H").getVisualBounds().getHeight();
      g.dispose();
      int[] fill = image.getRGB(0, 0, w, h, null, 0, w);
      int[] glow = glow(fill, w, h);
      float emojiX = replace ? (28 + lead + gap * 0.5F) / w : 0.0F;
      float emojiY = replace ? (baseline - capHeight * 0.5F) / h : 0.0F;
      SkyLyrics.Row[] rows = new SkyLyrics.Row[]{new SkyLyrics.Row(0, text.length(), edges, 0.0F, w, 0.0F, h, 0.5F)};
      return new SkyLyrics.Raster(
         id, w, h, fill, glow, emoji, emojiPixels, emoji != null ? style : null, emojiX, emojiY, replace ? gap / h : 0.0F, text, edges, rows, sized.getSize2D(), 1.0F
      );
   }

   /**
    * The poster layout: the line wrapped onto 2-3 rows, each shifted right of the one above. Returns null when the
    * line fits on one row, so short lines draw exactly as in the single-line layout. A "replace word" emoji sits
    * behind the rows instead.
    */
   private SkyLyrics.Raster rasterizeRows(int id, String text, float pixels, SpotifyHud.SkyEmojiStyle style, SkyLyrics.Layout layout) {
      Font base = this.fontFor(text);
      BufferedImage probe = new BufferedImage(1, 1, 2);
      Graphics2D measure = probe.createGraphics();
      hints(measure);
      Font sized = base.deriveFont(pixels);
      FontMetrics firstMetrics = measure.getFontMetrics(sized);
      List<SkyLines.Span> spans = SkyLines.split(text, layout.maxWords(), firstMetrics::stringWidth);
      if (spans.size() <= 1) {
         measure.dispose();
         return null;
      }

      FontMetrics metrics = firstMetrics;
      float stagger = layout.align() == SpotifyHud.SkyLineAlign.STAGGERED ? layout.stagger() * 2.0F * pixels : 0.0F;
      int count = spans.size();
      int widest = rowsWidth(text, spans, metrics, stagger);
      if (widest + 56 > 4096) {
         float shrink = 4040.0F / widest;
         sized = base.deriveFont(pixels * shrink);
         metrics = measure.getFontMetrics(sized);
         stagger *= shrink;
         widest = Math.min(4040, rowsWidth(text, spans, metrics, stagger));
      }

      measure.dispose();
      int ascent = metrics.getAscent();
      int descent = metrics.getDescent();
      int pitch = Math.round((ascent + descent) * 0.92F);
      int w = Math.max(1, widest) + 56;
      int h = ascent + descent + pitch * (count - 1) + 56;
      BufferedImage image = new BufferedImage(w, h, 2);
      Graphics2D g = image.createGraphics();
      hints(g);
      g.setFont(sized);
      g.setColor(Color.WHITE);
      SkyLyrics.Row[] rows = new SkyLyrics.Row[count];
      float overlap = (ascent + descent - pitch) * 0.5F;
      for (int r = 0; r < count; r++) {
         SkyLines.Span span = spans.get(r);
         String part = text.substring(span.start(), span.end());
         int partWidth = metrics.stringWidth(part);
         float x = switch (layout.align()) {
            case CENTER -> 28 + (widest - partWidth) * 0.5F;
            case LEFT -> 28;
            case RIGHT -> 28 + widest - partWidth;
            default -> 28 + r * stagger;
         };
         int baseline = 28 + ascent + r * pitch;
         g.drawString(part, x, baseline);
         float[] edges = new float[part.length() + 1];
         for (int i = 0; i <= part.length(); i++) {
            edges[i] = x + metrics.stringWidth(part.substring(0, i));
         }

         float rowTop = r == 0 ? 0.0F : baseline - ascent + overlap;
         float rowBottom = r == count - 1 ? h : baseline + descent - overlap;
         rows[r] = new SkyLyrics.Row(span.start(), span.end(), edges, 0.0F, w, rowTop, rowBottom, anchor(layout.align()));
      }

      g.dispose();
      int[] fill = image.getRGB(0, 0, w, h, null, 0, w);
      int[] glow = glow(fill, w, h);
      SkyEmoji.Match match = style != null ? SkyEmoji.match(text) : null;
      SkyEmoji emoji = match != null ? match.emoji() : null;
      int[] emojiPixels = emoji != null && !this.uploadedEmojis.contains(emoji) ? emoji.draw() : null;
      if (emojiPixels == null && emoji != null && !this.uploadedEmojis.contains(emoji)) {
         emoji = null;
      }

      SpotifyHud.SkyEmojiStyle shownStyle = style == SpotifyHud.SkyEmojiStyle.REPLACE_WORD ? SpotifyHud.SkyEmojiStyle.BEHIND : style;
      float single = ascent + descent + 56;
      return new SkyLyrics.Raster(
         id, w, h, fill, glow, emoji, emojiPixels, emoji != null ? shownStyle : null, 0.0F, 0.0F, 0.0F, text, rows[0].edges(), rows, sized.getSize2D(), h / single
      );
   }

   /** Where a row's own growth (Pulse) is anchored: 0 left edge, 0.5 middle, 1 right edge. */
   private static float anchor(SpotifyHud.SkyLineAlign align) {
      return switch (align) {
         case LEFT -> 0.0F;
         case RIGHT -> 1.0F;
         default -> 0.5F;
      };
   }

   private static int rowsWidth(String text, List<SkyLines.Span> spans, FontMetrics metrics, float stagger) {
      float widest = 1.0F;
      for (int r = 0; r < spans.size(); r++) {
         SkyLines.Span span = spans.get(r);
         widest = Math.max(widest, r * stagger + metrics.stringWidth(text.substring(span.start(), span.end())));
      }

      return (int)Math.ceil(widest);
   }

   private Font fontFor(String text) {
      if (this.font == null && !this.fontMissing) {
         try (InputStream in = SkyLyrics.class.getResourceAsStream("/assets/venti/fonts/manrope-bold.ttf")) {
            if (in != null) {
               this.font = Font.createFont(0, in);
            } else {
               this.fontMissing = true;
            }
         } catch (Exception var7) {
            this.fontMissing = true;
            LOGGER.warn("[Venti] Sky lyrics font couldn't load; using the system font", var7);
         }
      }

      return this.font != null && this.font.canDisplayUpTo(text) == -1 ? this.font : new Font("SansSerif", 1, 1);
   }

   private static void hints(Graphics2D g) {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
   }

   private static int[] glow(int[] fill, int w, int h) {
      float[] alpha = new float[w * h];

      for (int i = 0; i < alpha.length; i++) {
         alpha[i] = (fill[i] >>> 24) / 255.0F;
      }

      float[] scratch = new float[alpha.length];

      for (int pass = 0; pass < 2; pass++) {
         blurRows(alpha, scratch, w, h);
         blurColumns(scratch, alpha, w, h);
      }

      int[] out = new int[alpha.length];

      for (int i = 0; i < out.length; i++) {
         out[i] = Math.min(255, Math.round(alpha[i] * 400.0F)) << 24 | 16777215;
      }

      return out;
   }

   private static void blurRows(float[] from, float[] to, int w, int h) {
      float scale = 0.04761905F;

      for (int y = 0; y < h; y++) {
         int row = y * w;
         float sum = 0.0F;

         for (int x = 0; x <= Math.min(10, w - 1); x++) {
            sum += from[row + x];
         }

         for (int x = 0; x < w; x++) {
            to[row + x] = sum * scale;
            int add = x + 10 + 1;
            int drop = x - 10;
            if (add < w) {
               sum += from[row + add];
            }

            if (drop >= 0) {
               sum -= from[row + drop];
            }
         }
      }
   }

   private static void blurColumns(float[] from, float[] to, int w, int h) {
      float scale = 0.04761905F;

      for (int x = 0; x < w; x++) {
         float sum = 0.0F;

         for (int y = 0; y <= Math.min(10, h - 1); y++) {
            sum += from[y * w + x];
         }

         for (int y = 0; y < h; y++) {
            to[y * w + x] = sum * scale;
            int add = y + 10 + 1;
            int drop = y - 10;
            if (add < h) {
               sum += from[add * w + x];
            }

            if (drop >= 0) {
               sum -= from[drop * w + x];
            }
         }
      }
   }

   private static int withAlpha(int rgb, float alpha) {
      return Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24 | rgb & 16777215;
   }

   private static float wrap(float u) {
      return u - (float)Math.floor(u);
   }

   private static float wrapDelta(float delta) {
      return delta - Math.round(delta);
   }

   @Environment(EnvType.CLIENT)
   private record Raster(
      int id,
      int width,
      int height,
      int[] fill,
      int[] glow,
      SkyEmoji emoji,
      int[] emojiPixels,
      SpotifyHud.SkyEmojiStyle style,
      float emojiX,
      float emojiY,
      float emojiSize,
      String text,
      float[] edges,
      SkyLyrics.Row[] rows,
      float em,
      float heightScale
   ) {
   }

   /**
    * One row of text in a raster: characters {@code start} to {@code end} of the line, the x of each character edge
    * (image pixels), the part of the image that belongs to it (left/right/top/bottom, padding and glow included), and
    * which point of the row stays put when words in it grow (0 left, 0.5 middle, 1 right).
    */
   @Environment(EnvType.CLIENT)
   record Row(int start, int end, float[] edges, float left, float right, float top, float bottom, float anchor) {
   }

   /**
    * A region of the text image (x0..x1 by y0..y1, image pixels), drawn moved by dx/dy pixels and scaled about its
    * {@code pivot} (image x; the region's middle unless given). Left of {@code lit} it is drawn in the sung colors. A
    * non-zero {@code tint} draws it as an additive color copy instead (the glitch color split).
    */
   @Environment(EnvType.CLIENT)
   record Piece(float x0, float x1, float y0, float y1, float dx, float dy, float scale, float lit, int tint, float pivot) {
      Piece(float x0, float x1, float y0, float y1, float dx, float dy, float scale, float lit, int tint) {
         this(x0, x1, y0, y1, dx, dy, scale, lit, tint, (x0 + x1) * 0.5F);
      }
   }

   /** How the lyric line is laid out; the single-line layout ignores the other values so they don't re-draw it. */
   @Environment(EnvType.CLIENT)
   record Layout(boolean multi, int maxWords, float stagger, SpotifyHud.SkyLineAlign align) {
      static final SkyLyrics.Layout SINGLE = new SkyLyrics.Layout(false, 0, 0.0F, SpotifyHud.SkyLineAlign.STAGGERED);

      static SkyLyrics.Layout of(SpotifyHud module) {
         if (!module.skyMultiLine()) {
            return SINGLE;
         }

         SpotifyHud.SkyLineAlign align = module.skyLineAlign();
         return new SkyLyrics.Layout(true, module.skyMaxWords(), align == SpotifyHud.SkyLineAlign.STAGGERED ? module.skyStagger() : 0.0F, align);
      }
   }

   @Environment(EnvType.CLIENT)
   static final class Shown {
      final SkyTexture fill;
      final SkyTexture glow;
      final float aspect;
      final float u;
      final float phase = (float)(Math.random() * Math.PI * 2.0);
      float alpha;
      SkyTexture emoji;
      SpotifyHud.SkyEmojiStyle style;
      boolean right;
      float emojiX;
      float emojiY;
      float emojiSize;
      String text = "";
      float[] edges;
      int width;
      int height = 1;
      SkyLyrics.Row[] rows = new SkyLyrics.Row[0];
      float em = 96.0F;
      float heightScale = 1.0F;
      /** When each word unit was first sung (nanoTime), for Pulse and Bounce; 0 = not yet. */
      long[] reached;

      Shown(SkyTexture fill, SkyTexture glow, float aspect, float u) {
         this.fill = fill;
         this.glow = glow;
         this.aspect = aspect;
         this.u = u;
      }

      void close() {
         this.fill.close();
         this.glow.close();
      }
   }

   @Environment(EnvType.CLIENT)
   private final class Slot {
      private final float degrees;
      private final float pixels;
      private String wanted = "";
      private SpotifyHud.SkyEmojiStyle wantedStyle;
      private SkyLyrics.Layout wantedLayout = SkyLyrics.Layout.SINGLE;
      private volatile int request;
      private volatile SkyLyrics.Raster ready;
      private SkyLyrics.Shown current;
      private SkyLyrics.Shown leaving;

      Slot(float degrees, float pixels) {
         this.degrees = degrees;
         this.pixels = pixels;
      }

      void want(String text, SpotifyHud.SkyEmojiStyle style, float emojiScale, SkyLyrics.Layout layout) {
         if (!text.equals(this.wanted) || style != this.wantedStyle || !layout.equals(this.wantedLayout)) {
            this.wanted = text;
            this.wantedStyle = style;
            this.wantedLayout = layout;
            int id = ++this.request;
            this.ready = null;
            if (!text.isEmpty()) {
               SpotifyHud.SkyEmojiStyle emojis = System.nanoTime() - SkyLyrics.this.lastEmojiAt >= 5000000000L ? style : null;
               SkyLyrics.this.raster.submit(() -> {
                  try {
                     SkyLyrics.Raster made = SkyLyrics.this.rasterize(id, text, this.pixels, emojis, emojiScale, layout);
                     if (id == this.request) {
                        this.ready = made;
                     }
                  } catch (Error | RuntimeException var6) {
                     SkyLyrics.LOGGER.warn("[Venti] Sky lyrics couldn't draw a line", var6);
                  }
               });
            }
         }
      }

      void step(float dt, float u) {
         SkyLyrics.Raster made = this.ready;
         if (made != null && made.id() == this.request) {
            this.ready = null;
            this.retire();
            this.current = SkyLyrics.this.show(made, u);
         } else if (this.wanted.isEmpty()) {
            this.retire();
         }

         if (this.current != null) {
            this.current.alpha = Math.min(1.0F, this.current.alpha + dt * 2.6F);
         }

         if (this.leaving != null) {
            this.leaving.alpha -= dt * 2.6F;
            if (this.leaving.alpha <= 0.0F) {
               this.leaving.close();
               this.leaving = null;
            }
         }
      }

      boolean idle() {
         return this.current == null && this.leaving == null && this.wanted.isEmpty();
      }

      private void retire() {
         if (this.current != null) {
            if (this.leaving != null) {
               this.leaving.close();
            }

            this.leaving = this.current;
            this.current = null;
         }
      }

      void close() {
         this.wanted = "";
         this.request++;
         this.ready = null;
         if (this.current != null) {
            this.current.close();
         }

         if (this.leaving != null) {
            this.leaving.close();
         }

         this.current = null;
         this.leaving = null;
      }
   }
}
