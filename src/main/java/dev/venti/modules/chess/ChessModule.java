package dev.venti.modules.chess;

import static dev.venti.modules.chess.engine.Board.*;

import dev.venti.compat.Mc;
import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.chess.engine.Game;
import dev.venti.modules.view.ViewKeys;
import dev.venti.util.VentiChat;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class ChessModule extends Module {
   private final NumberSetting level = this.add("level", new NumberSetting("Difficulty", 10.0F, 1.0F, 10.0F).step(1.0F));
   private final NumberSetting thinkTime = this.add("think-time", new NumberSetting("Think Time (seconds)", 3.0F, 0.5F, 15.0F).step(0.5F));
   private final BooleanSetting evalBar = this.add("eval-bar-live", new BooleanSetting("Eval Bar While Playing", false));
   private final BooleanSetting legalDots = this.add("legal-dots", new BooleanSetting("Show Legal Moves", true));
   private final BooleanSetting coords = this.add("coords", new BooleanSetting("Coordinates", true));
   private final ModeSetting animation = this.add("anim-style", new ModeSetting("Animation", "Playful", "Smooth", "Playful", "Arcade", "Off"));
   private final ModeSetting bot = this.add("bot", new ModeSetting("Bot", "Venti", "Venti", "Brilliant Hunter", "Trickster"));
   private final ModeSetting analysisSpeed = this.add("analysis", new ModeSetting("Analysis Depth", "Normal", "Fast", "Normal", "Deep"));
   private final ModeSetting boardColors = this.add("board", new ModeSetting("Theme", "Moss", ChessTheme.names()));
   private final ModeSetting pieceStyle = this.add("pieces", new ModeSetting("Pieces", "Theme Default", "Theme Default", "Classic", "Flat", "Frost", "Royal", "Neon"));
   private final ModeSetting arrowColor = this.add("arrow-color", new ModeSetting("Arrow Color", "Orange", "Orange", "Green", "Red", "Blue", "Purple"));
   private final ModeSetting arrowSize = this.add("arrow-size", new ModeSetting("Arrow Thickness", "Normal", "Thin", "Normal", "Thick"));
   private final ModeSetting markColor = this.add("mark-color", new ModeSetting("Square Highlight Color", "Red", "Orange", "Green", "Red", "Blue", "Purple"));
   private final ModeSetting onlineVia = this.add("online-via", new ModeSetting("Online Moves Via", "Private (/msg)", "Private (/msg)", "All Chat"));
   private final BooleanSetting showOwnNet = this.add("online-show-own", new BooleanSetting("Show My Online Chess Messages", false));
   private final BooleanSetting hideOthersNet = this.add("online-hide-others", new BooleanSetting("Hide Other People's Chess Messages", true));
   private final StringSetting title = this.add("title", new StringSetting("Your Title", ""));
   private final BooleanSetting lock = this.add("lock", new BooleanSetting("Chess Lock (moves without -chess)", false));
   private final BooleanSetting sounds = this.add("sounds", new BooleanSetting("Sounds", true));
   private final NumberSetting volume = this.add("volume", new NumberSetting("Volume", 80.0F, 0.0F, 100.0F).step(1.0F));
   private final BooleanSetting chatReplies = this.add("chat-replies", new BooleanSetting("Reply In Chat When Board Is Closed", true));
   private final KeyMapping key;
   private boolean openPending;
   private static String confirmAction;
   private static long confirmAt;

   public ChessModule() {
      super("chess", "Chess", "Play chess against Venti's built-in engine on a board or blind from chat with -chess e4.", ModuleCategory.MISC, true);
      this.add("open-board", new ActionSetting("Open Chess Board", this::requestOpen));
      this.group("Engine/Engine", this.bot, this.level, this.thinkTime, this.title);
      this.group("Board/Board", this.boardColors, this.pieceStyle, this.evalBar, this.legalDots, this.coords, this.animation, this.analysisSpeed, this.arrowColor, this.arrowSize, this.markColor, this.onlineVia, this.showOwnNet, this.hideOthersNet);
      this.group("Sound/Sound", this.sounds, this.volume, this.chatReplies, this.lock);
      this.key = ViewKeys.register("key.venti.chess", -1);
      ChessMatch.get().setListener(this::onMove);
      ChessChat.register();
      ChessNet.register();
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         while (this.key.consumeClick()) {
            if (this.isEnabled()) {
               this.requestOpen();
            }
         }

         if (this.openPending && Mc.screen() == null) {
            this.openPending = false;
            Mc.setScreen(new ChessScreen());
         }

         ChessMatch.get().update();
      });
   }

   public static ChessModule get() {
      return Modules.get(ChessModule.class);
   }

   int level() {
      return Math.round(this.level.get());
   }

   void setLevel(int value) {
      this.level.set((float)Math.max(1, Math.min(10, value)));
      this.settings().save();
   }

   long thinkMs() {
      return Math.round(this.thinkTime.get() * 1000.0);
   }

   long minDelayMs() {
      return this.level() >= 8 ? 150L : 450L;
   }

   boolean evalBar() {
      return this.evalBar.get();
   }

   boolean legalDots() {
      return this.legalDots.get();
   }

   boolean coords() {
      return this.coords.get();
   }

   void toggleEvalBar() {
      this.evalBar.set(!this.evalBar.get());
      this.settings().save();
   }

   void toggleCoords() {
      this.coords.set(!this.coords.get());
      this.settings().save();
   }

   void toggleLegalDots() {
      this.legalDots.set(!this.legalDots.get());
      this.settings().save();
   }

   String bot() {
      return this.bot.get();
   }

   void cycleBot() {
      String[] modes = this.bot.modes();
      int i = java.util.Arrays.asList(modes).indexOf(this.bot.get());
      this.bot.set(modes[(i + 1) % modes.length]);
      this.settings().save();
   }

   static final String[] TITLES = {"GM", "IM", "FM", "CM", "NM", "WGM", "WIM", "WFM", "WCM", "SWGM"};

   String title() {
      return cleanTitle(this.title.get());
   }

   void setTitle(String title) {
      this.title.set(cleanTitle(title));
      this.settings().save();
   }

   static String cleanTitle(String raw) {
      if (raw == null) {
         return "";
      }

      String t = raw.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
      return t.equals("NONE") || t.equals("OFF") ? "" : t.substring(0, Math.min(6, t.length()));
   }

   int arrowColor() {
      return Math.max(0, java.util.Arrays.asList(this.arrowColor.modes()).indexOf(this.arrowColor.get()));
   }

   int arrowSize() {
      return Math.max(0, java.util.Arrays.asList(this.arrowSize.modes()).indexOf(this.arrowSize.get()));
   }

   int markColor() {
      return Math.max(0, java.util.Arrays.asList(this.markColor.modes()).indexOf(this.markColor.get()));
   }

   void setArrowColor(int i) {
      this.arrowColor.set(this.arrowColor.modes()[i]);
      this.settings().save();
   }

   void setArrowSize(int i) {
      this.arrowSize.set(this.arrowSize.modes()[i]);
      this.settings().save();
   }

   void setMarkColor(int i) {
      this.markColor.set(this.markColor.modes()[i]);
      this.settings().save();
   }

   boolean showOwnNet() {
      return this.showOwnNet.get();
   }

   boolean hideOthersNet() {
      return this.hideOthersNet.get();
   }

   String onlineVia() {
      return this.onlineVia.get();
   }

   String[] botModes() {
      return this.bot.modes();
   }

   void setBot(String name) {
      this.bot.set(name);
      this.settings().save();
   }

   static String botBlurb(String bot) {
      return switch (bot) {
         case "Brilliant Hunter" -> "sacrifices pieces whenever it's sound";
         case "Trickster" -> "sets traps and baits you into blunders";
         default -> "plays the strongest move it finds";
      };
   }

   String animation() {
      return this.animation.get();
   }

   void setAnimation(String mode) {
      this.animation.set(mode);
      this.settings().save();
   }

   void setPieces(String mode) {
      this.pieceStyle.set(mode);
      this.settings().save();
   }

   String analysisSpeed() {
      return this.analysisSpeed.get();
   }

   void cycleAnalysisSpeed() {
      String next = switch (this.analysisSpeed.get()) {
         case "Fast" -> "Normal";
         case "Normal" -> "Deep";
         default -> "Fast";
      };
      this.analysisSpeed.set(next);
      this.settings().save();
   }

   long analysisMs() {
      return switch (this.analysisSpeed.get()) {
         case "Fast" -> 120L;
         case "Deep" -> 900L;
         default -> 350L;
      };
   }

   boolean animate() {
      return !"Off".equals(this.animation.get());
   }

   ChessTheme theme() {
      return ChessTheme.byName(this.boardColors.get());
   }

   void setTheme(String name) {
      this.boardColors.set(name);
      this.settings().save();
   }

   String pieceStyle() {
      String style = this.pieceStyle.get();
      return "Theme Default".equals(style) ? this.theme().pieces() : style;
   }

   String pieceSetting() {
      return this.pieceStyle.get();
   }

   void cyclePieces() {
      String[] modes = this.pieceStyle.modes();
      int i = java.util.Arrays.asList(modes).indexOf(this.pieceStyle.get());
      this.pieceStyle.set(modes[(i + 1) % modes.length]);
      this.settings().save();
   }

   boolean locked() {
      return this.lock.get();
   }

   boolean sounds() {
      return this.sounds.get();
   }

   float volume() {
      return this.volume.get() / 100.0F;
   }

   void requestOpen() {
      this.openPending = true;
   }

   private void onMove(int move, String san, boolean byEngine, Game.Status status) {
      if (Mc.screen() instanceof ChessScreen || !this.chatReplies.get()) {
         return;
      }

      ChessMatch match = ChessMatch.get();
      Game game = match.game();
      if (byEngine && !san.isEmpty()) {
         int index = game.moves().size() - 1;
         MutableComponent msg = Component.literal((ChessNet.online() ? ChessNet.opponent() : "Venti") + " plays ").append(Component.literal(numbered(index, san)).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
         if (!status.over) {
            msg.append(Component.literal("  your move").withStyle(ChatFormatting.GRAY));
         }

         VentiChat.module("Chess", msg);
      }

      if (status.over) {
         VentiChat.module("Chess", Component.literal(status.text).withStyle(ChatFormatting.GOLD));
      }
   }

   static String numbered(int index, String san) {
      return (index / 2 + 1) + (index % 2 == 0 ? ". " : "... ") + san;
   }

   public static void command(String prefix, List<String> args) {
      ChessModule module = get();
      if (module == null) {
         return;
      }

      ChessMatch match = ChessMatch.get();
      if (args.isEmpty()) {
         if (!module.isEnabled()) {
            VentiChat.error("Turn on the Chess module first.");
            return;
         }

         module.requestOpen();
         return;
      }

      String first = args.get(0).toLowerCase(Locale.ROOT);
      switch (first) {
         case "new", "white", "w", "black", "b", "random" -> {
            String action = first.equals("w") || first.equals("new") ? "white" : first.equals("b") ? "black" : first;
            if (inProgress() && !confirmed(action)) {
               VentiChat.module("Chess", Component.literal("A game is in progress. Type " + prefix + "chess " + first + " again within 10 seconds to start a new one.").withStyle(ChatFormatting.YELLOW));
               return;
            }

            int color = action.equals("white") ? WHITE : action.equals("black") ? BLACK : Math.random() < 0.5 ? WHITE : BLACK;
            match.newGame(color);
            VentiChat.module("Chess", Component.literal(color == WHITE ? "New game, you're White. Play with " + (module.locked() ? prefix + "e4" : prefix + "chess e4") : "New game, you're Black. Venti moves first."));
         }
         case "lock" -> {
            module.lock.set(true);
            module.settings().save();
            VentiChat.module("Chess", Component.literal("Chess lock on: type moves like " + prefix + "e4 or " + prefix + "Nf3 without " + prefix + "chess. " + prefix + "chess unlock turns it off."));
         }
         case "unlock" -> {
            module.lock.set(false);
            module.settings().save();
            VentiChat.module("Chess", Component.literal("Chess lock off."));
         }
         case "challenge", "vs", "duel", "invite" -> {
            if (args.size() < 2) {
               VentiChat.error("Use " + prefix + "chess challenge <player> [white|black|random].");
               return;
            }

            ChessNet.challenge(args.get(1), args.size() > 2 ? args.get(2).toLowerCase(Locale.ROOT) : null);
         }
         case "accept" -> ChessNet.accept();
         case "decline", "deny" -> ChessNet.decline();
         case "via", "online" -> {
            if (args.size() > 1) {
               String v = args.get(1).toLowerCase(Locale.ROOT);
               module.onlineVia.set(v.startsWith("a") || v.startsWith("pub") || v.startsWith("c") ? "All Chat" : "Private (/msg)");
               module.settings().save();
            } else {
               module.onlineVia.set(module.onlineVia.get().startsWith("All") ? "Private (/msg)" : "All Chat");
               module.settings().save();
            }

            VentiChat.module("Chess", Component.literal("Online moves go via " + module.onlineVia.get() + "."));
         }
         case "showmine", "show" -> {
            module.showOwnNet.set(!module.showOwnNet.get());
            module.settings().save();
            VentiChat.module("Chess", Component.literal(module.showOwnNet.get() ? "Your online chess messages are now visible in chat." : "Your online chess messages are hidden again."));
         }
         case "hideothers", "others" -> {
            module.hideOthersNet.set(!module.hideOthersNet.get());
            module.settings().save();
            VentiChat.module("Chess", Component.literal(module.hideOthersNet.get() ? "Other people's chess messages are hidden." : "Other people's chess messages are now visible."));
         }
         case "undo", "takeback" -> {
            if (ChessNet.online() && !match.game().status().over) {
               VentiChat.error("No takebacks in online games.");
               return;
            }

            match.undo();
            VentiChat.module("Chess", Component.literal("Took back your last move. " + lastLine(match.game())));
         }
         case "resign" -> {
            if (!inProgress()) {
               VentiChat.module("Chess", Component.literal("No game in progress."));
               return;
            }

            if (!confirmed("resign")) {
               VentiChat.module("Chess", Component.literal("Resign this game? Type " + prefix + "chess resign again within 10 seconds to confirm.").withStyle(ChatFormatting.YELLOW));
               return;
            }

            match.resign();
         }
         case "open", "board", "gui" -> module.requestOpen();
         case "moves", "pgn" -> VentiChat.module("Chess", Component.literal(pgn(match.game())));
         case "fen" -> VentiChat.module("Chess", Component.literal(match.game().board().fen()));
         case "bot", "style" -> {
            if (args.size() > 1) {
               String want = String.join(" ", args.subList(1, args.size())).toLowerCase(java.util.Locale.ROOT);
               String found = null;
               for (String m : module.bot.modes()) {
                  if (m.toLowerCase(java.util.Locale.ROOT).startsWith(want) || m.toLowerCase(java.util.Locale.ROOT).replace(" ", "").startsWith(want.replace(" ", ""))) {
                     found = m;
                  }
               }

               if (found == null) {
                  VentiChat.error("Bots: Venti, Brilliant Hunter, Trickster.");
                  return;
               }

               module.bot.set(found);
               module.settings().save();
            } else {
               module.cycleBot();
            }

            VentiChat.module("Chess", Component.literal("Bot: " + module.bot() + " - " + botBlurb(module.bot()) + "."));
         }
         case "level", "difficulty" -> {
            if (args.size() < 2) {
               VentiChat.module("Chess", Component.literal("Difficulty " + module.level() + "/10."));
               return;
            }

            try {
               module.setLevel(Integer.parseInt(args.get(1)));
               VentiChat.module("Chess", Component.literal("Difficulty set to " + module.level() + "/10."));
            } catch (NumberFormatException e) {
               VentiChat.error("Use " + prefix + "chess level 1-10.");
            }
         }
         case "title" -> {
            if (args.size() > 1) {
               module.setTitle(args.get(1));
            }

            String t = module.title();
            VentiChat.module("Chess", Component.literal(t.isEmpty() ? "No title. Use " + prefix + "chess title <GM|IM|FM|CM|WGM|...|anything>." : "Your title: " + t + " (" + prefix + "chess title none to remove)."));
         }
         case "help", "?" -> VentiChat.module("Chess", Component.literal(prefix + "chess opens the board. " + prefix + "chess <move> plays a move (e4, Nf3, exd5, O-O, e8=Q, e2e4). Also: new, black, random, undo, resign, moves, fen, level <1-10>, bot [venti|brilliant|trickster], title <GM|IM|...|none>, lock, unlock. Online vs another Venti user: challenge <player> [white|black], accept, decline, via [msg|all], show (see your own move messages), others (toggle hiding other people's)."));
         default -> playChat(prefix, String.join("", args));
      }
   }

   private static void playChat(String prefix, String text) {
      ChessMatch match = ChessMatch.get();
      Game game = match.game();
      if (!match.started() || game.status().over) {
         match.newGame(WHITE);
         VentiChat.module("Chess", Component.literal("New game, you're White."));
      }

      int index = game.moves().size();
      String error = tryMove(text);
      if (error != null) {
         if (error.startsWith("~")) {
            VentiChat.module("Chess", Component.literal(error.substring(1)).withStyle(ChatFormatting.GRAY));
         } else {
            VentiChat.error(error);
         }

         return;
      }

      VentiChat.module("Chess", Component.literal("You play ").append(Component.literal(numbered(index, game.sans().get(index))).withStyle(ChatFormatting.WHITE)));
   }

   static String tryMove(String text) {
      ChessMatch match = ChessMatch.get();
      Game game = match.game();
      if (game.status().over) {
         return "The game is over. Start a new one first.";
      }

      if (!match.playerTurn()) {
         return "~Venti is still thinking...";
      }

      int move = game.parse(text);
      if (move == -1) {
         ChessSounds.play(ChessSounds.Kind.ILLEGAL);
         return "\"" + text + "\" could be more than one move, add the starting file or rank (like Nbd2).";
      }

      if (move == 0) {
         ChessSounds.play(ChessSounds.Kind.ILLEGAL);
         return "\"" + text + "\" isn't a legal move here. " + lastLine(game);
      }

      return match.playerMove(move, true) ? null : "Couldn't play that move.";
   }

   static boolean inProgress() {
      ChessMatch match = ChessMatch.get();
      return match.started() && !match.game().moves().isEmpty() && !match.game().status().over;
   }

   private static boolean confirmed(String action) {
      long now = System.currentTimeMillis();
      if (action.equals(confirmAction) && now - confirmAt < 10000L) {
         confirmAction = null;
         return true;
      }

      confirmAction = action;
      confirmAt = now;
      return false;
   }

   private static final java.util.regex.Pattern MOVE = java.util.regex.Pattern.compile(
      "([KQRBNkqrbn]?[a-h]?[1-8]?[xX]?[a-h][1-8](=?[QRBNqrbn])?|[Oo0]-?[Oo0](-?[Oo0])?|[a-h][1-8][a-h][1-8][qrbnQRBN]?)[+#!?]*"
   );

   public static boolean lockedMove(String prefix, String name, List<String> args) {
      ChessModule module = get();
      if (module == null || !module.isEnabled() || !module.locked() || !args.isEmpty() || name == null || !MOVE.matcher(name).matches()) {
         return false;
      }

      playChat(prefix, name);
      return true;
   }

   private static String lastLine(Game game) {
      if (game.moves().isEmpty()) {
         return "Start position.";
      }

      int i = game.moves().size() - 1;
      return "Last move: " + numbered(i, game.sans().get(i));
   }

   static String pgn(Game game) {
      List<String> sans = game.sans();
      if (sans.isEmpty()) {
         return "No moves yet.";
      }

      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < sans.size(); i++) {
         if (i % 2 == 0) {
            sb.append(i / 2 + 1).append(". ");
         }

         sb.append(sans.get(i)).append(' ');
      }

      return sb.toString().trim();
   }
}
