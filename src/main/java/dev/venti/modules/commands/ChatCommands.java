package dev.venti.modules.commands;

import dev.venti.VentiClient;
import dev.venti.compat.Mc;
import dev.venti.gui.Theme;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.friends.Friends;
import dev.venti.modules.party.PartyCommands;
import dev.venti.modules.sky.CustomSkyModule;
import dev.venti.modules.view.CopyCoordsModule;
import dev.venti.util.VentiChat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public final class ChatCommands {
   private static boolean sendingRaw;

   private ChatCommands() {
   }

   public static boolean sendingRaw() {
      return sendingRaw;
   }

   public static List<Module> modules() {
      List<Module> out = new ArrayList<>();
      for (Module module : Modules.sorted()) {
         if (!(module instanceof Theme)) {
            out.add(module);
         }
      }

      return out;
   }

   public static List<String> moduleIds() {
      return modules().stream().map(Module::id).toList();
   }

   public static List<String> categoryNames() {
      return Arrays.stream(ModuleCategory.values()).map(c -> c.label.toLowerCase(Locale.ROOT)).toList();
   }

   static void run(CommandsModule owner, String body) {
      String p = owner.prefix();
      CommandLine line = CommandLine.parse(body);
      if (line == null) {
         return;
      }

      if (dev.venti.modules.chess.ChessModule.lockedMove(p, body.strip().split("\\s+")[0], line.args())) {
         return;
      }

      CommandSpec spec = CommandSpec.find(line.name());
      if (spec == null) {
         unknown(p, line);
         return;
      }

      switch (spec.name()) {
         case "help" -> help(p, line);
         case "toggle" -> toggle(p, spec, line);
         case "bind" -> bind(p, spec, line);
         case "unbind" -> unbind(p, spec, line);
         case "binds" -> binds(p);
         case "modules" -> modulesList(p, line);
         case "gui" -> VentiClient.requestMenu();
         case "ping" -> ping();
         case "fps" -> VentiChat.send(Component.literal("FPS: ").append(Component.literal(String.valueOf(Minecraft.getInstance().getFps())).withStyle(accent())));
         case "coords" -> coords();
         case "clear" -> Mc.chat().clearMessages(false);
         case "reload" -> reload();
         case "say" -> say(p, spec, line);
         case "ai" -> ai(p, spec, line);
         case "chess" -> dev.venti.modules.chess.ChessModule.command(p, line.args());
         case "bullying" -> dev.venti.modules.misc.BullyingModule.command(line.arg(0));
         case "stats" -> dev.venti.modules.hud.SessionStatsModule.command(p, line.arg(0));
         case "words" -> dev.venti.modules.misc.WordCounterModule.command(p, line.arg(0));
         case "friend" -> friend(p, spec, line);
         case "config", "format" -> dev.venti.modules.chatformat.ChatFormatCommands.run(p, spec, line);
         case "whisper", "reply", "wreply", "party", "partychat" -> PartyCommands.run(p, spec, line);
         case "waypoint" -> {
            dev.venti.modules.waypoints.WaypointsModule wp = dev.venti.modules.waypoints.WaypointsModule.get();
            if (wp != null) {
               wp.chatCommand(p, line.rest());
            }
         }
         case "rank", "crank" -> dev.venti.modules.friends.RankCommands.run(p, spec, line);
         case "badge" -> dev.venti.modules.view.BadgeCommands.run(p, line);
         default -> unknown(p, line);
      }
   }

   private static void unknown(String p, CommandLine line) {
      MutableComponent msg = Component.literal("Unknown command " + p + line.name() + ".").withStyle(VentiChat.color(VentiChat.RED));
      NameMatcher.Result<Module> asModule = NameMatcher.find(line.name(), modules(), Module::id, Module::name);
      CommandSpec close = CommandSpec.closest(line.name());
      if (asModule.match() != null) {
         msg.append(Component.literal(" Did you mean ").withStyle(VentiChat.color(VentiChat.RED)))
            .append(suggest(p + "toggle " + asModule.match().id()))
            .append(Component.literal("?").withStyle(VentiChat.color(VentiChat.RED)));
      } else if (close != null) {
         msg.append(Component.literal(" Did you mean ").withStyle(VentiChat.color(VentiChat.RED)))
            .append(suggest(p + close.name()))
            .append(Component.literal("?").withStyle(VentiChat.color(VentiChat.RED)));
      }

      msg.append(Component.literal(" Type ").withStyle(VentiChat.color(VentiChat.MUTED))).append(suggest(p + "help")).append(Component.literal(" for the list.").withStyle(VentiChat.color(VentiChat.MUTED)));
      VentiChat.send(msg);
   }

   private static void usage(String p, CommandSpec spec) {
      VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED)).append(suggest(spec.usage(p))));
   }

   private static void help(String p, CommandLine line) {
      if (line.arg(0) != null) {
         CommandSpec spec = CommandSpec.find(line.arg(0).replaceFirst("^" + java.util.regex.Pattern.quote(p), ""));
         if (spec == null) {
            VentiChat.error("No command called " + line.arg(0) + ".");
            return;
         }

         MutableComponent msg = suggest(spec.usage(p)).append(Component.literal("  " + spec.description()).withStyle(VentiChat.color(VentiChat.MUTED)));
         if (!spec.aliases().isEmpty()) {
            msg.append(Component.literal("  Aliases: " + String.join(", ", spec.aliases().stream().map(a -> p + a).toList())).withStyle(VentiChat.color(VentiChat.MUTED)));
         }

         VentiChat.send(msg);
         return;
      }

      VentiChat.send(Component.literal("Commands").withStyle(accent()).append(Component.literal(" (click one to type it; only you see these)").withStyle(VentiChat.color(VentiChat.MUTED))));
      for (CommandSpec spec : CommandSpec.ALL) {
         MutableComponent row = Component.literal("  ")
            .append(suggestion(spec.usage(p), p + spec.name() + (spec.args().isEmpty() ? "" : " "), spec))
            .append(Component.literal("  " + spec.description()).withStyle(VentiChat.color(VentiChat.MUTED)));
         Mc.chatMessage(row);
      }
   }

   private static Module module(String p, CommandSpec spec, String typed) {
      if (typed == null) {
         usage(p, spec);
         return null;
      }

      NameMatcher.Result<Module> found = NameMatcher.find(typed, modules(), Module::id, Module::name);
      if (found.match() != null) {
         return found.match();
      }

      MutableComponent msg = Component.literal("No module called \"" + typed + "\".").withStyle(VentiChat.color(VentiChat.RED));
      if (!found.ambiguous().isEmpty()) {
         msg.append(Component.literal(" It could be: ").withStyle(VentiChat.color(VentiChat.RED)));
         List<Module> options = found.ambiguous();
         for (int i = 0; i < options.size() && i < 8; i++) {
            if (i > 0) {
               msg.append(Component.literal(", ").withStyle(VentiChat.color(VentiChat.MUTED)));
            }

            msg.append(suggest(p + spec.name() + " " + options.get(i).id(), options.get(i).name()));
         }
      } else if (found.suggestion() != null) {
         msg.append(Component.literal(" Did you mean ").withStyle(VentiChat.color(VentiChat.RED)))
            .append(suggest(p + spec.name() + " " + found.suggestion().id(), found.suggestion().name()))
            .append(Component.literal("?").withStyle(VentiChat.color(VentiChat.RED)));
      } else {
         msg.append(Component.literal(" See ").withStyle(VentiChat.color(VentiChat.MUTED))).append(suggest(p + "modules"));
      }

      VentiChat.send(msg);
      return null;
   }

   private static void toggle(String p, CommandSpec spec, CommandLine line) {
      Module module = module(p, spec, line.arg(0));
      if (module == null) {
         return;
      }

      boolean target;
      String state = line.arg(1);
      if (state == null) {
         target = !module.isEnabled();
      } else {
         switch (state.toLowerCase(Locale.ROOT)) {
            case "on", "true", "enable", "enabled", "1", "yes" -> target = true;
            case "off", "false", "disable", "disabled", "0", "no" -> target = false;
            default -> {
               usage(p, spec);
               return;
            }
         }
      }

      if (module.isEnabled() == target) {
         VentiChat.send(Component.literal(module.name()).withStyle(VentiChat.color(VentiChat.accentLight())).append(Component.literal(" is already " + (target ? "on" : "off"))));
         return;
      }

      module.setEnabled(target);
      if (!module.announcesToggles()) {
         VentiChat.toggled(module.name(), target);
      }
   }

   private static void bind(String p, CommandSpec spec, CommandLine line) {
      Module module = module(p, spec, line.arg(0));
      if (module == null) {
         return;
      }

      if (line.arg(1) == null) {
         usage(p, spec);
         return;
      }

      int key = KeyNames.parse(line.arg(1));
      if (key == KeyNames.MOUSE) {
         VentiChat.error("Module binds work with keyboard keys only, not mouse buttons.");
         return;
      } else if (key == KeyNames.UNKNOWN) {
         VentiChat.send(
            Component.literal("Unknown key \"" + line.arg(1) + "\".").withStyle(VentiChat.color(VentiChat.RED))
               .append(Component.literal(" Try a letter or digit, F1-F25, RSHIFT, LALT, RCTRL, SPACE, TAB, KP1, HOME or none.").withStyle(VentiChat.color(VentiChat.MUTED)))
         );
         return;
      } else if (key == KeyNames.NONE) {
         setBind(module, -1);
         VentiChat.send(Component.literal("Unbound ").append(Component.literal(module.name()).withStyle(VentiChat.color(VentiChat.accentLight()))));
         return;
      }

      setBind(module, key);
      MutableComponent msg = Component.literal("Bound ")
         .append(Component.literal(module.name()).withStyle(VentiChat.color(VentiChat.accentLight())))
         .append(Component.literal(" to "))
         .append(Component.literal(Theme.keyName(key)).withStyle(accent()));
      List<String> others = new ArrayList<>();
      for (Module other : modules()) {
         if (other != module && other.settings().bind == key) {
            others.add(other.name());
         }
      }

      if (!others.isEmpty()) {
         msg.append(Component.literal(" (also toggles " + String.join(", ", others) + ")").withStyle(VentiChat.color(VentiChat.MUTED)));
      }

      VentiChat.send(msg);
   }

   private static void unbind(String p, CommandSpec spec, CommandLine line) {
      Module module = module(p, spec, line.arg(0));
      if (module != null) {
         setBind(module, -1);
         VentiChat.send(Component.literal("Unbound ").append(Component.literal(module.name()).withStyle(VentiChat.color(VentiChat.accentLight()))));
      }
   }

   private static void setBind(Module module, int key) {
      module.settings().bind = key;
      module.settings().save();
   }

   private static void binds(String p) {
      MutableComponent msg = Component.literal("Binds: ");
      int count = 0;
      for (Module module : modules()) {
         if (module.settings().bind > 0) {
            if (count++ > 0) {
               msg.append(Component.literal(", ").withStyle(VentiChat.color(VentiChat.MUTED)));
            }

            msg.append(suggest(p + "bind " + module.id() + " ", module.name()).withStyle(VentiChat.color(VentiChat.accentLight())))
               .append(Component.literal(" " + Theme.keyName(module.settings().bind)).withStyle(accent()));
         }
      }

      if (count == 0) {
         VentiChat.send(Component.literal("No module has a key yet. Use ").append(suggest(p + "bind <module> <key>")));
      } else {
         VentiChat.send(msg);
      }
   }

   private static void modulesList(String p, CommandLine line) {
      List<ModuleCategory> categories = Arrays.asList(ModuleCategory.values());
      if (line.arg(0) != null) {
         NameMatcher.Result<ModuleCategory> found = NameMatcher.find(line.arg(0), categories, c -> c.label, c -> c.name());
         if (found.match() == null) {
            VentiChat.error("No category called \"" + line.arg(0) + "\". Categories: " + String.join(", ", categoryNames()) + ".");
            return;
         }

         categories = List.of(found.match());
      }

      boolean first = true;
      for (ModuleCategory category : categories) {
         List<Module> in = modules().stream().filter(m -> m.category() == category).toList();
         if (in.isEmpty()) {
            continue;
         }

         long on = in.stream().filter(Module::isEnabled).count();
         MutableComponent row = Component.literal(category.label).withStyle(accent()).append(Component.literal(" (" + on + "/" + in.size() + " on): ").withStyle(VentiChat.color(VentiChat.MUTED)));
         for (int i = 0; i < in.size(); i++) {
            Module module = in.get(i);
            if (i > 0) {
               row.append(Component.literal(", ").withStyle(VentiChat.color(VentiChat.MUTED)));
            }

            row.append(
               Component.literal(module.name())
                  .withStyle(
                     Style.EMPTY
                        .withColor(net.minecraft.network.chat.TextColor.fromRgb(module.isEnabled() ? VentiChat.GREEN : VentiChat.MUTED))
                        .withClickEvent(new ClickEvent.SuggestCommand(p + "toggle " + module.id()))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal((module.isEnabled() ? "On" : "Off") + ". Click to type " + p + "toggle " + module.id())))
                  )
            );
         }

         if (first) {
            VentiChat.send(row);
            first = false;
         } else {
            Mc.chatMessage(Component.literal("  ").append(row));
         }
      }
   }

   private static void ping() {
      Minecraft mc = Minecraft.getInstance();
      ClientPacketListener connection = mc.getConnection();
      if (connection == null || mc.player == null) {
         VentiChat.error("Join a world first.");
         return;
      }

      PlayerInfo info = connection.getPlayerInfo(mc.player.getUUID());
      if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null && !mc.getSingleplayerServer().isPublished()) {
         VentiChat.send(Component.literal("Ping: ").append(Component.literal("0 ms").withStyle(VentiChat.color(VentiChat.GREEN))).append(Component.literal(" (singleplayer)").withStyle(VentiChat.color(VentiChat.MUTED))));
      } else if (info == null) {
         VentiChat.error("This server doesn't list your ping.");
      } else {
         int ms = info.getLatency();
         int color = ms < 80 ? VentiChat.GREEN : ms < 150 ? 0xE8D36A : ms < 300 ? 0xF0A35E : VentiChat.RED;
         VentiChat.send(Component.literal("Ping: ").append(Component.literal(ms + " ms").withStyle(VentiChat.color(color))));
      }
   }

   private static void coords() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         VentiChat.error("Join a world first.");
         return;
      }

      CopyCoordsModule copy = Modules.get(CopyCoordsModule.class);
      String text = copy != null ? copy.ownPosition(mc.player, mc.level) : mc.player.blockPosition().toShortString();
      mc.keyboardHandler.setClipboard(text);
      VentiChat.send(Component.literal("Copied ").withStyle(VentiChat.color(VentiChat.GREEN)).append(Component.literal(text)));
   }

   private static void reload() {
      CustomSkyModule sky = Modules.get(CustomSkyModule.class);
      if (sky != null) {
         sky.reloadPicture();
      }

      Minecraft.getInstance().reloadResourcePacks();
      VentiChat.info("Reloading pictures and resource packs...");
   }

   private static void say(String p, CommandSpec spec, CommandLine line) {
      Minecraft mc = Minecraft.getInstance();
      if (line.rest().isEmpty()) {
         usage(p, spec);
         return;
      }

      if (mc.getConnection() == null) {
         VentiChat.error("Join a world first.");
         return;
      }

      sendingRaw = true;
      try {
         mc.getConnection().sendChat(line.rest());
      } finally {
         sendingRaw = false;
      }
   }

   private static void ai(String p, CommandSpec spec, CommandLine line) {
      if (line.arg(0) == null || !line.arg(0).equalsIgnoreCase("reset")) {
         usage(p, spec);
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() == null) {
         VentiChat.error("Join a world first.");
         return;
      }

      mc.getConnection().sendCommand("like something difficult with like 500 letters ??");
   }

   private static void friend(String p, CommandSpec spec, CommandLine line) {
      String action = line.arg(0) == null ? "" : line.arg(0).toLowerCase(Locale.ROOT);
      String name = line.arg(1);
      switch (action) {
         case "add", "a" -> {
            if (name == null) {
               VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED)).append(suggest(p + "friend add <name>")));
            } else if (!Friends.validName(name)) {
               VentiChat.error("\"" + name + "\" isn't a valid player name.");
            } else {
               Friends.Entry added = Friends.add(name);
               if (added == null) {
                  VentiChat.send(friendName(Friends.find(name).name()).append(Component.literal(" is already your friend.")));
               } else {
                  VentiChat.send(Component.literal("Added ").append(friendName(added.name())).append(Component.literal(" to your friends.")));
               }
            }
         }
         case "remove", "del", "delete", "rm" -> {
            if (name == null) {
               VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED)).append(suggest(p + "friend remove <name>")));
            } else {
               Friends.Entry removed = Friends.remove(name);
               if (removed == null) {
                  VentiChat.error(name + " isn't on your friends list.");
               } else {
                  VentiChat.send(Component.literal("Removed ").append(friendName(removed.name())).append(Component.literal(" from your friends.")));
               }
            }
         }
         case "list", "ls" -> {
            List<Friends.Entry> all = Friends.all();
            if (all.isEmpty()) {
               VentiChat.send(Component.literal("You have no friends added yet. ").append(suggest(p + "friend add <name>")));
               return;
            }

            MutableComponent msg = Component.literal("Friends (" + all.size() + "): ");
            for (int i = 0; i < all.size(); i++) {
               Friends.Entry e = all.get(i);
               if (i > 0) {
                  msg.append(Component.literal(", ").withStyle(VentiChat.color(VentiChat.MUTED)));
               }

               boolean online = Friends.isOnline(e);
               msg.append(
                  Component.literal(e.name())
                     .withStyle(
                        VentiChat.color(online ? VentiChat.GREEN : VentiChat.accentLight())
                           .withHoverEvent(new HoverEvent.ShowText(Component.literal((online ? "Online. " : "") + "Click to type " + p + "friend remove " + e.name())))
                           .withClickEvent(new ClickEvent.SuggestCommand(p + "friend remove " + e.name()))
                     )
               );
            }

            VentiChat.send(msg);
         }
         case "clear" -> {
            int count = Friends.all().size();
            if (count == 0) {
               VentiChat.info("Your friends list is already empty.");
               friendClearAt = 0L;
            } else if (System.nanoTime() - friendClearAt < 5_000_000_000L) {
               friendClearAt = 0L;
               int n = Friends.clear();
               VentiChat.send(Component.literal("Cleared " + n + (n == 1 ? " friend." : " friends.")).withStyle(VentiChat.color(VentiChat.GREEN)));
            } else {
               friendClearAt = System.nanoTime();
               VentiChat.send(
                  Component.literal("This removes all " + count + (count == 1 ? " friend" : " friends") + ". Type ")
                     .append(suggest(p + "friend clear"))
                     .append(Component.literal(" again within 5 seconds to confirm."))
               );
            }
         }
         default -> usage(p, spec);
      }
   }

   private static long friendClearAt;

   private static MutableComponent friendName(String name) {
      return Component.literal(name).withStyle(VentiChat.color(VentiChat.accentLight()));
   }

   private static Style accent() {
      return VentiChat.color(mix());
   }

   private static int mix() {
      Theme theme = Theme.get();
      return theme == null ? VentiChat.BLUE : theme.accentRgb();
   }

   public static MutableComponent suggest(String command) {
      return suggest(command, command);
   }

   public static MutableComponent suggest(String command, String label) {
      return Component.literal(label)
         .withStyle(
            Style.EMPTY
               .withColor(net.minecraft.network.chat.TextColor.fromRgb(VentiChat.accentLight()))
               .withClickEvent(new ClickEvent.SuggestCommand(command))
               .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to type " + command)))
         );
   }

   private static MutableComponent suggestion(String label, String command, CommandSpec spec) {
      String hover = spec.description() + (spec.aliases().isEmpty() ? "" : "\nAliases: " + String.join(", ", spec.aliases()));
      return Component.literal(label)
         .withStyle(
            Style.EMPTY
               .withColor(net.minecraft.network.chat.TextColor.fromRgb(VentiChat.accentLight()))
               .withClickEvent(new ClickEvent.SuggestCommand(command))
               .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover)))
         );
   }
}
