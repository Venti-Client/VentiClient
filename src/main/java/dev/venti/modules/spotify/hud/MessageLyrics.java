package dev.venti.modules.spotify.hud;

import dev.venti.imgui.ImGuiManager;
import dev.venti.modules.spotify.SpotifyHud;
import dev.venti.modules.spotify.spotify.Lyrics;
import dev.venti.modules.spotify.spotify.NowPlaying;
import dev.venti.modules.spotify.spotify.SyncedLyrics;
import imgui.ImDrawList;
import imgui.ImFont;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

final class MessageLyrics {
   private static final float POP_RATE = 4.2F;
   private static final float LEAVE_RATE = 2.6F;
   private static final float SLIDE_RATE = 12.0F;
   private static final float GROW_RATE = 16.0F;
   private static final long MS_PER_LETTER = 70L;
   private static final String[] PREVIEW = {"hey are you listening to this", "yeah this song goes hard", "turn it up"};
   private final List<Bubble> bubbles = new ArrayList<>();
   private Bubble dots;
   private NowPlaying lastTrack;
   private int lastFirst = -1;
   private boolean nextMine;
   private boolean previewing;
   private long lastFrame;

   boolean visible() {
      return !this.bubbles.isEmpty() || this.dots != null;
   }

   void render(ImDrawList dl, boolean editMode, float screenW, float screenH) {
      long now = System.nanoTime();
      float dt = this.lastFrame == 0L ? 0.0F : Math.min((now - this.lastFrame) / 1.0E9F, 0.1F);
      this.lastFrame = now;
      SpotifyHud module = SpotifyHud.active();
      boolean on = module != null && module.messageText();
      NowPlaying track = on ? module.nowPlaying() : null;
      boolean playing = track != null && track.playing();
      long position = playing ? track.positionAt(System.currentTimeMillis()) + 200L : 0L;
      if (on && playing) {
         this.stopPreview();
         this.follow(module, track, position);
      } else if (on && editMode) {
         this.preview();
      } else {
         this.stopPreview();
         this.leaveAll();
         this.lastFirst = -1;
      }

      if (module != null) {
         this.trim(module.messageCount());
      }

      this.step(dt);
      if (!this.visible() || module == null) {
         return;
      }

      ImFont font = ImGuiManager.getInstance().hudTextFont();
      if (font == null) {
         return;
      }

      float s = ImGuiManager.getInstance().uiScale() * module.messageSize();
      float px = Math.round(15.0F * s);
      float padX = 11.0F * s;
      float padY = 7.0F * s;
      float lineGap = 2.0F * s;
      float gap = 6.0F * s;
      float column = 300.0F * s;
      float maxText = column * 0.72F - padX * 2.0F;
      float left = module.messageX() / 100.0F * screenW - column * 0.5F;
      float y = module.messageY() / 100.0F * screenH;
      float clock = now / 1.0E9F;
      List<Bubble> drawn = new ArrayList<>(this.bubbles);
      if (this.dots != null) {
         drawn.add(this.dots);
      }

      int receiptAt = -1;
      boolean seen = false;
      for (int i = drawn.size() - 1; i >= 0; i--) {
         Bubble each = drawn.get(i);
         if (each.leaving) {
            continue;
         }

         if (each.mine && !each.typing) {
            receiptAt = i;
            break;
         }

         if (!each.mine) {
            seen = true;
         }
      }

      float receiptPx = Math.round(11.0F * s);
      float receiptH = receiptPx + 3.0F * s;
      for (int i = drawn.size() - 1; i >= 0; i--) {
         Bubble bubble = drawn.get(i);
         bubble.receipt += ((i == receiptAt ? 1.0F : 0.0F) - bubble.receipt) * Math.min(1.0F, dt * SLIDE_RATE);
         if (i == receiptAt) {
            bubble.seen = seen;
         }

         y -= bubble.receipt * receiptH;
         float targetW;
         float targetH;
         if (bubble.typing) {
            targetW = 46.0F * s;
            targetH = px + padY * 2.0F;
         } else {
            int shownChars = bubble.shownChars(this.previewing || !playing, position);
            if (bubble.rows == null || bubble.rowsPx != px || bubble.rowsChars != shownChars) {
               bubble.rows = wrap(font, px, bubble.text.substring(0, shownChars), maxText);
               bubble.rowsPx = px;
               bubble.rowsChars = shownChars;
            }

            float textW = 0.0F;
            for (String row : bubble.rows) {
               textW = Math.max(textW, font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, row));
            }

            int rows = Math.max(1, bubble.rows.length);
            targetW = Math.max(textW, px * 0.6F) + padX * 2.0F;
            targetH = rows * px + (rows - 1) * lineGap + padY * 2.0F;
         }

         bubble.w = Float.isNaN(bubble.w) ? targetW : bubble.w + (targetW - bubble.w) * Math.min(1.0F, dt * GROW_RATE);
         bubble.h = Float.isNaN(bubble.h) ? targetH : bubble.h + (targetH - bubble.h) * Math.min(1.0F, dt * GROW_RATE);
         float w = bubble.w;
         float h = bubble.h;
         float target = y - h;
         bubble.y = Float.isNaN(bubble.y) ? target : bubble.y + (target - bubble.y) * Math.min(1.0F, dt * SLIDE_RATE);
         y = target - gap;
         float alpha = bubble.leaving ? Math.max(0.0F, bubble.fade) : 1.0F;
         if (alpha <= 0.003F) {
            continue;
         }

         float pop = easeOutBack(Math.min(1.0F, bubble.pop));
         float x = bubble.mine ? left + column - w : left;
         float drift = bubble.leaving ? (1.0F - bubble.fade) * -10.0F * s : 0.0F;
         float ox = bubble.mine ? x + w : x;
         float oy = bubble.y + h;
         float bx0 = ox + (x - ox) * pop;
         float bx1 = ox + (x + w - ox) * pop;
         float by0 = oy + (bubble.y - oy) * pop + drift;
         float by1 = oy + drift;
         if (by1 - by0 < 1.0F || bx1 - bx0 < 1.0F) {
            continue;
         }

         int fill = bubble.mine ? module.messageMineColor() : module.messageReplyColor();
         float fillAlpha = alpha * Math.min(1.0F, bubble.pop * 2.0F) * (fill >>> 24) / 255.0F;
         float radius = Math.min(14.0F * s, (by1 - by0) * 0.5F);
         dl.addRectFilled(bx0, by0, bx1, by1, abgr(fill, fillAlpha), radius);
         float tail = 6.0F * s * pop;
         if (bubble.mine) {
            dl.addTriangleFilled(bx1 - radius, by1, bx1 + tail, by1, bx1 - radius * 0.2F, by1 - radius, abgr(fill, fillAlpha));
         } else {
            dl.addTriangleFilled(bx0 + radius, by1, bx0 - tail, by1, bx0 + radius * 0.2F, by1 - radius, abgr(fill, fillAlpha));
         }

         if (bubble.receipt > 0.02F && pop > 0.6F) {
            String label = bubble.seen ? "Seen" : "Sent";
            float lw = font.calcTextSizeAX(receiptPx, Float.MAX_VALUE, 0.0F, label);
            dl.addText(font, Math.round(receiptPx), bx1 - lw - 2.0F * s, by1 + 2.0F * s, abgr(0xFFB8B8C0, alpha * bubble.receipt * 0.9F), label);
         }

         int ink = readableOn(fill);
         float inner = alpha * clamp((bubble.pop - 0.35F) / 0.4F);
         if (inner <= 0.003F || pop <= 0.6F) {
            continue;
         }

         if (bubble.typing) {
            float cx = (bx0 + bx1) * 0.5F;
            float cy = (by0 + by1) * 0.5F;
            for (int d = 0; d < 3; d++) {
               float wave = (float)Math.sin(clock * 7.0F - d * 0.9F);
               float bounce = Math.max(0.0F, wave) * 3.0F * s;
               float dotAlpha = inner * (0.45F + 0.55F * Math.max(0.0F, wave));
               dl.addCircleFilled(cx + (d - 1) * 9.0F * s, cy - bounce, 3.2F * s, abgr(ink, dotAlpha));
            }
         } else {
            float ty = by0 + padY * pop;
            for (String row : bubble.rows) {
               dl.addText(font, Math.round(px * Math.min(1.0F, pop)), bx0 + padX * pop, ty, abgr(ink, inner), row);
               ty += (px + lineGap) * pop;
            }
         }
      }
   }

   void release() {
      this.bubbles.clear();
      this.dots = null;
      this.lastFirst = -1;
      this.lastTrack = null;
      this.previewing = false;
   }

   private void follow(SpotifyHud module, NowPlaying track, long position) {
      if (this.lastTrack == null || !this.lastTrack.sameTrack(track)) {
         this.leaveAll();
         this.lastFirst = -1;
         this.nextMine = false;
      }

      this.lastTrack = track;
      Lyrics lyrics = module.lyricsFor(track);
      if (lyrics == null || lyrics.status() != Lyrics.Status.SYNCED) {
         this.dots = null;
         return;
      }

      SyncedLyrics synced = lyrics.synced();
      int index = synced.indexAt(position);
      if (index < 0) {
         if (this.lastFirst != -1) {
            this.leaveAll();
            this.lastFirst = -1;
         }

         this.dots = null;
         return;
      }

      int first = synced.firstWithTimeOf(index);
      int last = synced.lastWithTimeOf(index);
      long start = synced.line(first).timeMs();
      long next = last + 1 < synced.size() ? synced.line(last + 1).timeMs() : start + 4000L;
      long duration = Math.max(300L, next - start);
      if (first != this.lastFirst) {
         if (first < this.lastFirst || first > this.lastFirst + 4 && this.lastFirst >= 0) {
            this.leaveAll();
            this.nextMine = false;
         }

         this.lastFirst = first;
         this.dots = null;
         String text = joined(synced, first, last);
         if (text.isEmpty()) {
            this.leaveAll();
            this.nextMine = false;
         } else {
            float share = module.messageTypeMore() ? 0.45F : 0.75F;
            long reveal = Math.min((long)(duration * share), Math.max(400L, text.length() * MS_PER_LETTER));
            this.bubbles.add(new Bubble(text, this.nextMine, start, reveal));
            this.nextMine = !this.nextMine;
         }
      }

      boolean another = last + 1 < synced.size() && !joined(synced, last + 1, synced.lastWithTimeOf(last + 1)).isEmpty();
      Bubble current = this.bubbles.isEmpty() ? null : this.bubbles.get(this.bubbles.size() - 1);
      boolean speaking = current != null && !current.leaving && current.start == start;
      boolean more = module.messageTypeMore();
      long dotsAt = start + (long)(duration * (more ? 0.5F : 0.78F));
      boolean wantDots = another && speaking && duration >= (more ? 600L : 900L) && position >= Math.max(start + current.reveal, dotsAt);
      if (wantDots && this.dots == null) {
         this.dots = Bubble.typing(this.nextMine);
      } else if (!wantDots && this.dots != null && !this.dots.leaving) {
         this.dots.leaving = true;
      }
   }

   private static String joined(SyncedLyrics synced, int first, int last) {
      StringBuilder text = new StringBuilder();
      for (int i = first; i <= last; i++) {
         SyncedLyrics.Line line = synced.line(i);
         if (!line.isGap()) {
            String part = line.text().strip();
            if (!part.isEmpty()) {
               if (!text.isEmpty()) {
                  text.append(' ');
               }

               text.append(part);
            }
         }
      }

      return text.toString();
   }

   private void preview() {
      if (!this.previewing) {
         this.leaveAll();
         this.dots = null;
         this.previewing = true;
         for (int i = 0; i < PREVIEW.length; i++) {
            Bubble bubble = new Bubble(PREVIEW[i], i % 2 == 1, 0L, 0L);
            bubble.pop = 1.0F;
            this.bubbles.add(bubble);
         }

         this.dots = Bubble.typing(true);
         this.dots.pop = 1.0F;
      }
   }

   private void stopPreview() {
      if (this.previewing) {
         this.previewing = false;
         this.bubbles.clear();
         this.dots = null;
      }
   }

   private void leaveAll() {
      for (Bubble bubble : this.bubbles) {
         bubble.leaving = true;
      }

      if (this.dots != null) {
         this.dots.leaving = true;
      }
   }

   private void trim(int max) {
      int live = 0;
      for (int i = this.bubbles.size() - 1; i >= 0; i--) {
         Bubble bubble = this.bubbles.get(i);
         if (!bubble.leaving && ++live > max) {
            bubble.leaving = true;
         }
      }
   }

   private void step(float dt) {
      Iterator<Bubble> it = this.bubbles.iterator();
      while (it.hasNext()) {
         if (it.next().advance(dt)) {
            it.remove();
         }
      }

      if (this.dots != null && this.dots.advance(dt)) {
         this.dots = null;
      }
   }

   private static String[] wrap(ImFont font, float px, String text, float maxWidth) {
      List<String> rows = new ArrayList<>();
      StringBuilder row = new StringBuilder();
      for (String word : text.split("\\s+")) {
         if (word.isEmpty()) {
            continue;
         }

         String tryRow = row.isEmpty() ? word : row + " " + word;
         if (!row.isEmpty() && font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, tryRow) > maxWidth) {
            rows.add(row.toString());
            row.setLength(0);
            row.append(word);
         } else {
            row.setLength(0);
            row.append(tryRow);
         }
      }

      if (!row.isEmpty()) {
         rows.add(row.toString());
      }

      return rows.toArray(new String[0]);
   }

   private static float easeOutBack(float t) {
      float c = 1.9F;
      float u = t - 1.0F;
      return 1.0F + (c + 1.0F) * u * u * u + c * u * u;
   }

   private static float clamp(float v) {
      return Math.max(0.0F, Math.min(1.0F, v));
   }

   private static int readableOn(int argb) {
      float r = (argb >> 16 & 0xFF) / 255.0F;
      float g = (argb >> 8 & 0xFF) / 255.0F;
      float b = (argb & 0xFF) / 255.0F;
      return 0.299F * r + 0.587F * g + 0.114F * b > 0.62F ? 0xFF111111 : 0xFFFFFFFF;
   }

   private static int abgr(int argb, float alpha) {
      int a = Math.round(clamp(alpha) * 255.0F);
      return a << 24 | (argb & 0xFF) << 16 | argb & 0xFF00 | argb >> 16 & 0xFF;
   }

   private static final class Bubble {
      final String text;
      final boolean mine;
      final boolean typing;
      final long start;
      final long reveal;
      String[] rows;
      float rowsPx;
      int rowsChars = -1;
      float receipt;
      boolean seen;
      int frozenChars = -1;
      float pop;
      float fade = 1.0F;
      float y = Float.NaN;
      float w = Float.NaN;
      float h = Float.NaN;
      boolean leaving;

      Bubble(String text, boolean mine, long start, long reveal) {
         this(text, mine, false, start, reveal);
      }

      private Bubble(String text, boolean mine, boolean typing, long start, long reveal) {
         this.text = text;
         this.mine = mine;
         this.typing = typing;
         this.start = start;
         this.reveal = reveal;
      }

      static Bubble typing(boolean mine) {
         return new Bubble("", mine, true, 0L, 0L);
      }

      int shownChars(boolean whole, long position) {
         if (this.frozenChars >= 0) {
            return this.frozenChars;
         }

         int chars;
         if (whole || this.reveal <= 0L) {
            chars = this.text.length();
         } else {
            float t = clamp((position - this.start) / (float)this.reveal);
            chars = Math.max(1, Math.round(this.text.length() * t));
         }

         if (this.leaving || chars >= this.text.length()) {
            this.frozenChars = chars;
         }

         return chars;
      }

      boolean advance(float dt) {
         this.pop = Math.min(1.0F, this.pop + dt * POP_RATE);
         if (this.leaving) {
            this.fade -= dt * LEAVE_RATE;
            return this.fade <= 0.0F;
         }

         return false;
      }
   }
}
