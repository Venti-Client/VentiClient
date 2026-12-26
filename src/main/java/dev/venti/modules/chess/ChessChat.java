package dev.venti.modules.chess;

import com.mojang.authlib.GameProfile;
import dev.venti.imgui.ImGuiManager;
import dev.venti.util.SafeChat;
import imgui.ImDrawList;
import imgui.ImFont;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;

final class ChessChat {
   private static final String[] SEPARATORS = {": ", " » ", "» ", " > ", "> ", " >> ", " | "};
   private static final long LIFE_MS = 16000L;
   private static final int MAX = 7;
   private static final List<Msg> MESSAGES = new ArrayList<>();
   private static volatile long watchingUntil;
   private static boolean registered;

   private static final class Msg {
      final String name;
      final String text;
      final boolean mine;
      final long at;
      float y = Float.NaN;
      String[] rows;
      float rowsPx;

      Msg(String name, String text, boolean mine) {
         this.name = name;
         this.text = text;
         this.mine = mine;
         this.at = System.currentTimeMillis();
      }
   }

   private ChessChat() {
   }

   static void register() {
      if (registered) {
         return;
      }

      registered = true;
      ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) -> {
         if (watching()) {
            SafeChat.run("Chess Chat", () -> onChat(message, signed, sender));
         }
      });
      ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
         if (!overlay && watching()) {
            SafeChat.run("Chess Chat", () -> onGame(message));
         }
      });
   }

   static void watch() {
      watchingUntil = System.currentTimeMillis() + 600L;
   }

   private static boolean watching() {
      return System.currentTimeMillis() < watchingUntil;
   }

   private static void onChat(Component message, PlayerChatMessage signed, GameProfile sender) {
      if (sender == null) {
         onGame(message);
         return;
      }

      String body = signed != null ? signed.signedContent() : message.getString();
      String name = sender.name();
      if (signed == null) {
         int at = body.indexOf(name);
         if (at >= 0) {
            String rest = body.substring(at + name.length());
            for (String sep : new String[]{"> ", ": ", " » ", "» ", " > "}) {
               if (rest.startsWith(sep)) {
                  body = rest.substring(sep.length());
                  break;
               }
            }
         }
      }

      add(name, body);
   }

   private static void onGame(Component message) {
      String text = message.getString();
      int split = -1;
      int length = 0;
      for (String separator : SEPARATORS) {
         int at = text.indexOf(separator);
         if (at > 0 && at <= 80 && (split < 0 || at < split)) {
            split = at;
            length = separator.length();
         }
      }

      if (split < 0) {
         return;
      }

      String sender = senderIn(text.substring(0, split));
      if (sender != null) {
         add(sender, text.substring(split + length));
      }
   }

   private static String senderIn(String prefix) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() == null) {
         return null;
      }

      String lower = prefix.toLowerCase(Locale.ROOT);
      String best = null;
      for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
         String name = info.getProfile().name();
         if (name.length() >= 3 && lower.contains(name.toLowerCase(Locale.ROOT)) && (best == null || name.length() > best.length())) {
            best = name;
         }
      }

      return best;
   }

   private static String me() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         return mc.player.getGameProfile().name();
      }

      return mc.getUser() != null ? mc.getUser().getName() : "";
   }

   private static void add(String name, String body) {
      String text = body.replaceAll("\u00a7.", "").strip();
      if (text.isEmpty()) {
         return;
      }

      boolean mine = name.equalsIgnoreCase(me());
      synchronized (MESSAGES) {
         MESSAGES.add(new Msg(name, text.length() > 240 ? text.substring(0, 240) + "..." : text, mine));
         while (MESSAGES.size() > MAX * 2) {
            MESSAGES.remove(0);
         }
      }

      ChessSounds.play(ChessSounds.Kind.PREMOVE);
   }

   static void render(ImDrawList dl, float left, float top, float width, float bottom, float s) {
      List<Msg> list;
      long now = System.currentTimeMillis();
      synchronized (MESSAGES) {
         MESSAGES.removeIf(m -> now - m.at > LIFE_MS + 600L);
         list = new ArrayList<>(MESSAGES);
      }

      if (list.isEmpty() || width < 60.0F * s) {
         return;
      }

      ImGuiManager ui = ImGuiManager.getInstance();
      ImFont font = ui.hudTextFont() != null ? ui.hudTextFont() : ui.moduleFont();
      ImFont small = ui.smallFont();
      float px = Math.round(14.0F * s);
      float namePx = Math.round(11.0F * s);
      float padX = 11.0F * s;
      float padY = 7.0F * s;
      float avatar = 26.0F * s;
      float gapGroup = 10.0F * s;
      float gap = 3.0F * s;
      float lineGap = 2.0F * s;
      float maxText = Math.min(width - avatar - 8.0F * s, 300.0F * s) * 0.86F - padX * 2.0F;
      float dt = Math.min(0.1F, imgui.ImGui.getIO().getDeltaTime());
      float y = bottom;
      int start = Math.max(0, list.size() - MAX);
      for (int i = list.size() - 1; i >= start; i--) {
         Msg m = list.get(i);
         if (m.rows == null || m.rowsPx != px) {
            m.rows = wrap(font, px, m.text, maxText);
            m.rowsPx = px;
         }

         Msg below = i + 1 < list.size() ? list.get(i + 1) : null;
         Msg above = i > start ? list.get(i - 1) : null;
         boolean lastOfGroup = below == null || !below.name.equals(m.name);
         boolean firstOfGroup = above == null || !above.name.equals(m.name);
         float textW = 0.0F;
         for (String row : m.rows) {
            textW = Math.max(textW, font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, row));
         }

         int rows = Math.max(1, m.rows.length);
         float w = textW + padX * 2.0F;
         float h = rows * px + (rows - 1) * lineGap + padY * 2.0F;
         float nameH = firstOfGroup && !m.mine ? namePx + 4.0F * s : 0.0F;
         if (below != null && !lastOfGroup) {
            y += gapGroup - gap;
         }

         float target = y - h;
         m.y = Float.isNaN(m.y) ? target : m.y + (target - m.y) * Math.min(1.0F, dt * 12.0F);
         y = target - nameH - gapGroup;
         if (m.y + h < top) {
            break;
         }

         long age = now - m.at;
         float alpha = age > LIFE_MS ? Math.max(0.0F, 1.0F - (age - LIFE_MS) / 600.0F) : 1.0F;
         float t = Math.min(1.0F, age / 260.0F);
         float u = t - 1.0F;
         float pop = 1.0F + 2.9F * u * u * u + 1.9F * u * u;
         if (alpha <= 0.01F || pop <= 0.02F) {
            continue;
         }

         float bxL = m.mine ? left + width - w : left + avatar + 8.0F * s;
         float ox = m.mine ? bxL + w : bxL;
         float oy = m.y + h;
         float x0 = ox + (bxL - ox) * pop;
         float x1 = ox + (bxL + w - ox) * pop;
         float y0 = oy + (m.y - oy) * pop;
         float y1 = oy;
         int fill = m.mine ? 0xFF0084FF : 0xFF3A3B3C;
         float big = Math.min(17.0F * s, (y1 - y0) * 0.5F);
         float tight = 5.0F * s;
         boolean tightTop = !firstOfGroup;
         boolean tightBottom = !lastOfGroup;
         int col = abgr(fill, alpha);
         dl.addRectFilled(x0, y0, x1, y1, col, big);
         if (m.mine) {
            if (tightTop) {
               dl.addRectFilled(x1 - big, y0, x1, y0 + big, col, tight);
            }

            if (tightBottom) {
               dl.addRectFilled(x1 - big, y1 - big, x1, y1, col, tight);
            }
         } else {
            if (tightTop) {
               dl.addRectFilled(x0, y0, x0 + big, y0 + big, col, tight);
            }

            if (tightBottom) {
               dl.addRectFilled(x0, y1 - big, x0 + big, y1, col, tight);
            }
         }

         if (pop > 0.6F) {
            float ty = y0 + padY * pop;
            for (String row : m.rows) {
               dl.addText(font, Math.round(px), x0 + padX, ty, abgr(0xFFFFFFFF, alpha), row);
               ty += px + lineGap;
            }
         }

         if (!m.mine && firstOfGroup) {
            dl.addText(small, Math.round(namePx), bxL + padX * 0.5F, m.y - namePx - 3.0F * s, abgr(0xFFB0B3B8, alpha), m.name);
         }

         if (!m.mine && lastOfGroup) {
            float ax = left + avatar * 0.5F;
            float ay = y1 - avatar * 0.5F;
            int hue = Math.abs(m.name.toLowerCase(Locale.ROOT).hashCode());
            int[] palette = {0xFFE0479A, 0xFF7B61FF, 0xFF00A884, 0xFFF2994A, 0xFF2D9CDB, 0xFFEB5757, 0xFF9B51E0};
            dl.addCircleFilled(ax, ay, avatar * 0.5F * pop, abgr(palette[hue % palette.length], alpha), 28);
            String initial = m.name.substring(0, 1).toUpperCase(Locale.ROOT);
            float ipx = Math.round(13.0F * s);
            float iw = font.calcTextSizeAX(ipx, Float.MAX_VALUE, 0.0F, initial);
            if (pop > 0.6F) {
               dl.addText(font, Math.round(ipx), ax - iw * 0.5F, ay - ipx * 0.55F, abgr(0xFFFFFFFF, alpha), initial);
            }
         }
      }
   }

   private static String[] wrap(ImFont font, float px, String text, float maxWidth) {
      List<String> rows = new ArrayList<>();
      StringBuilder row = new StringBuilder();
      for (String word : text.split("\\s+")) {
         if (word.isEmpty()) {
            continue;
         }

         while (font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, word) > maxWidth && word.length() > 1) {
            int cut = word.length() - 1;
            while (cut > 1 && font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, word.substring(0, cut)) > maxWidth) {
               cut--;
            }

            if (!row.isEmpty()) {
               rows.add(row.toString());
               row.setLength(0);
            }

            rows.add(word.substring(0, cut));
            word = word.substring(cut);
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

   private static int abgr(int argb, float alpha) {
      int a = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * ((argb >>> 24) / 255.0F) * 255.0F);
      return a << 24 | (argb & 0xFF) << 16 | argb & 0xFF00 | argb >> 16 & 0xFF;
   }
}
