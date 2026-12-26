package dev.venti.modules.chess;

import static dev.venti.modules.chess.engine.Board.*;

import com.mojang.authlib.GameProfile;
import dev.venti.modules.chess.engine.Board;
import dev.venti.modules.chess.engine.Game;
import dev.venti.modules.commands.CommandsModule;
import dev.venti.util.SafeChat;
import dev.venti.util.VentiChat;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

final class ChessNet {
   static final String TAG = ChessWire.TAG;
   private static final long INVITE_MS = 120000L;
   private static boolean registered;
   private static String opponent;
   private static String gameId;
   private static String inviteFrom;
   private static String inviteId;
   private static int inviteColor;
   private static long inviteAt;
   private static String sentTo;
   private static String sentId;
   private static int sentColor;
   private static long sentAt;

   private ChessNet() {
   }

   static void register() {
      if (registered) {
         return;
      }

      registered = true;
      ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, timestamp) -> SafeChat.allow("Chess Online", () -> !handle(signed != null ? signed.signedContent() : message.getString(), message.getString(), sender)));
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || SafeChat.allow("Chess Online", () -> !handle(message.getString(), message.getString(), null)));
   }

   static boolean online() {
      return opponent != null;
   }

   static String opponent() {
      return opponent;
   }

   static void end() {
      opponent = null;
      gameId = null;
   }

   private static String prefix() {
      CommandsModule m = CommandsModule.get();
      return m == null ? "-" : m.prefix();
   }

   private static String me() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         return mc.player.getGameProfile().name();
      }

      return mc.getUser() != null ? mc.getUser().getName() : "";
   }

   private static String viaMode() {
      ChessModule m = ChessModule.get();
      return m == null ? "Private (/msg)" : m.onlineVia();
   }

   private static boolean send(String to, String human, String body) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() == null) {
         VentiChat.error("Join a server first.");
         return false;
      }

      String text = (human.isEmpty() ? "" : human + " ") + TAG + " " + body;
      if (viaMode().startsWith("All")) {
         mc.getConnection().sendChat(text);
      } else {
         mc.getConnection().sendCommand("minecraft:msg " + to + " " + text);
      }

      return true;
   }

   private static String newId() {
      String chars = "abcdefghijkmnpqrstuvwxyz23456789";
      StringBuilder b = new StringBuilder();
      for (int i = 0; i < 4; i++) {
         b.append(chars.charAt(ThreadLocalRandom.current().nextInt(chars.length())));
      }

      return b.toString();
   }

   private static String onlineName(String want) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() == null) {
         return null;
      }

      for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
         String name = info.getProfile().name();
         if (name.equalsIgnoreCase(want)) {
            return name;
         }
      }

      return null;
   }

   static void challenge(String target, String colorArg) {
      String name = onlineName(target);
      if (name == null) {
         VentiChat.error(target + " isn't online here.");
         return;
      }

      if (name.equalsIgnoreCase(me())) {
         VentiChat.error("You can't challenge yourself.");
         return;
      }

      int mine = colorArg == null || colorArg.startsWith("r") ? (ThreadLocalRandom.current().nextBoolean() ? WHITE : BLACK) : colorArg.startsWith("b") ? BLACK : WHITE;
      String id = newId();
      if (send(name, "[Venti Chess] sent a chess challenge!", id + " " + ChessWire.tag(me()) + " " + ChessWire.tag(name) + " invite " + (mine == WHITE ? "b" : "w"))) {
         sentTo = name;
         sentId = id;
         sentColor = mine;
         sentAt = System.currentTimeMillis();
         VentiChat.module("Chess", Component.literal("Challenged " + name + " (you'd be " + (mine == WHITE ? "White" : "Black") + "). They need Venti and to type " + prefix() + "chess accept. Moves go via " + viaMode() + "."));
      }
   }

   static void accept() {
      if (inviteFrom == null || System.currentTimeMillis() - inviteAt > INVITE_MS) {
         VentiChat.error("No pending chess challenge.");
         return;
      }

      String from = inviteFrom;
      String id = inviteId;
      int color = inviteColor;
      inviteFrom = null;
      if (send(from, "accepted, game on!", id + " " + ChessWire.tag(me()) + " " + ChessWire.tag(from) + " accept")) {
         start(from, id, color);
      }
   }

   static void decline() {
      if (inviteFrom == null) {
         VentiChat.error("No pending chess challenge.");
         return;
      }

      send(inviteFrom, "declined", inviteId + " " + ChessWire.tag(me()) + " " + ChessWire.tag(inviteFrom) + " decline");
      VentiChat.module("Chess", Component.literal("Declined " + inviteFrom + "'s challenge."));
      inviteFrom = null;
   }

   static void leave() {
      if (opponent == null) {
         return;
      }

      ChessMatch match = ChessMatch.get();
      if (!match.game().status().over) {
         send(opponent, "resigned", gameId + " " + ChessWire.tag(me()) + " " + ChessWire.tag(opponent) + " resign");
      }

      end();
   }

   private static void start(String who, String id, int color) {
      opponent = who;
      gameId = id;
      ChessMatch.get().newOnlineGame(color);
      VentiChat.module("Chess", Component.literal("Online game vs " + who + " started. You're " + (color == WHITE ? "White, your move." : "Black, " + who + " moves first.")).withStyle(ChatFormatting.GREEN));
      ChessModule m = ChessModule.get();
      if (m != null) {
         m.requestOpen();
      }
   }

   static void sendMove(int ply, int move) {
      if (opponent == null) {
         return;
      }

      String uci = Board.name(Board.from(move)) + Board.name(Board.to(move)) + (Board.promo(move) != 0 ? String.valueOf("pnbrqk".charAt(Board.promo(move))) : "");
      send(opponent, played(ply), gameId + " " + ChessWire.tag(me()) + " " + ChessWire.tag(opponent) + " m " + ply + " " + uci);
   }

   private static String played(int ply) {
      java.util.List<String> sans = ChessMatch.get().game().sans();
      return ply < sans.size() ? ChessModule.numbered(ply, sans.get(ply)) : "";
   }

   static void sendResign() {
      if (opponent != null) {
         send(opponent, "resigned", gameId + " " + ChessWire.tag(me()) + " " + ChessWire.tag(opponent) + " resign");
      }
   }

   private static boolean handle(String body, String full, GameProfile sender) {
      String text = ChessWire.find(body) >= 0 ? body : full;
      int at = ChessWire.find(text);
      if (at < 0) {
         return false;
      }

      String[] p = ChessWire.parse(text);
      ChessModule module = ChessModule.get();
      boolean showMine = module != null && module.showOwnNet();
      boolean hideOthers = module == null || module.hideOthersNet();
      if (p == null || p.length < 4) {
         return hideOthers;
      }

      String id = p[0];
      String to = p[2];
      String cmd = p[3];
      String me = me();
      String meTag = ChessWire.tag(me);
      boolean ownEcho = p[1].equalsIgnoreCase(meTag) || sender != null && sender.name().equalsIgnoreCase(me);
      boolean mine = ownEcho || to.equalsIgnoreCase(meTag);
      boolean hide = mine ? !showMine : hideOthers;
      if (ownEcho || !to.equalsIgnoreCase(meTag)) {
         return hide;
      }

      String from = resolve(p[1]);
      if (from == null) {
         return hide;
      }

      if (sender != null && !sender.name().equalsIgnoreCase(from)) {
         return hide;
      }

      if (sender == null && !ChessWire.contains(text.substring(0, at), from)) {
         return hide;
      }

      Minecraft.getInstance().execute(() -> SafeChat.run("Chess Online", () -> act(id, from, cmd, p)));
      return hide;
   }

   private static String resolve(String tag) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() == null) {
         return null;
      }

      for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
         String name = info.getProfile().name();
         if (ChessWire.tag(name).equalsIgnoreCase(tag)) {
            return name;
         }
      }

      return null;
   }

   private static void act(String id, String from, String cmd, String[] p) {
      ChessMatch match = ChessMatch.get();
      switch (cmd) {
         case "invite" -> {
            if (p.length < 5) {
               return;
            }

            inviteFrom = from;
            inviteId = id;
            inviteColor = p[4].startsWith("b") ? BLACK : WHITE;
            inviteAt = System.currentTimeMillis();
            ChessSounds.play(ChessSounds.Kind.START);
            VentiChat.module("Chess", Component.literal(from + " challenged you to chess (you'd be " + (inviteColor == WHITE ? "White" : "Black") + "). Type " + prefix() + "chess accept or " + prefix() + "chess decline.").withStyle(ChatFormatting.GOLD));
         }
         case "accept" -> {
            if (sentTo != null && sentTo.equalsIgnoreCase(from) && id.equals(sentId) && System.currentTimeMillis() - sentAt < INVITE_MS) {
               sentTo = null;
               start(from, id, sentColor);
            }
         }
         case "decline" -> {
            if (sentTo != null && sentTo.equalsIgnoreCase(from) && id.equals(sentId)) {
               sentTo = null;
               VentiChat.module("Chess", Component.literal(from + " declined your challenge."));
            }
         }
         case "m" -> {
            if (!from.equalsIgnoreCase(opponent) || !id.equals(gameId) || p.length < 6) {
               return;
            }

            int ply;
            try {
               ply = Integer.parseInt(p[4]);
            } catch (NumberFormatException e) {
               return;
            }

            Game game = match.game();
            if (ply < game.moves().size()) {
               return;
            }

            if (ply > game.moves().size()) {
               VentiChat.error("Chess games out of sync with " + from + " (missed a move).");
               return;
            }

            int move = game.parse(p[5]);
            if (move == 0 || !match.remoteMove(move)) {
               VentiChat.error(from + " sent an illegal move: " + p[5]);
            }
         }
         case "resign" -> {
            if (from.equalsIgnoreCase(opponent) && id.equals(gameId)) {
               match.remoteResign();
               VentiChat.module("Chess", Component.literal(from + " resigned. You win!").withStyle(ChatFormatting.GREEN));
               end();
            }
         }
         default -> {
         }
      }
   }
}
