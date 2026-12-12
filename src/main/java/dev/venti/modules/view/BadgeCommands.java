package dev.venti.modules.view;

import dev.venti.compat.Mc;
import dev.venti.modules.commands.ChatCommands;
import dev.venti.modules.commands.CommandLine;
import dev.venti.modules.commands.CommandSpec;
import dev.venti.modules.friends.Friends;
import dev.venti.util.SafeChat;
import dev.venti.util.VentiChat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

@Environment(EnvType.CLIENT)
public final class BadgeCommands {
   private static final List<String> ACTIONS = List.of("give", "remove", "list");

   private BadgeCommands() {
   }

   public static List<String> complete(CommandSpec.Arg kind, String action, List<String> players) {
      String a = action == null ? "" : action.toLowerCase(Locale.ROOT);
      List<String> out = new ArrayList<>();
      switch (kind) {
         case BADGE_ACTION -> out.addAll(ACTIONS);
         case BADGE_PLAYER -> {
            if (a.equals("give")) {
               out.addAll(players);
            } else if (a.equals("remove")) {
               for (NametagBadges.Holder holder : NametagBadges.holders()) {
                  out.add(holder.name);
               }
            }
         }
         case BADGE_ID -> {
            if (a.equals("give")) {
               for (NametagBadges.Badge badge : NametagBadges.badges()) {
                  out.add(quoted(badge.name));
               }
            }
         }
         default -> {
         }
      }

      return out;
   }

   public static void run(String p, CommandLine line) {
      SafeChat.run("Nametag Badges", () -> command(p, line));
   }

   private static void command(String p, CommandLine line) {
      String action = line.arg(0) == null ? "" : line.arg(0).toLowerCase(Locale.ROOT);
      String who = line.arg(1);
      switch (action) {
         case "give", "set", "add" -> {
            String id = joined(line);
            if (who == null || id == null) {
               usage(p + "badge give <player> <badge>");
               return;
            }

            List<NametagBadges.Badge> badges = NametagBadges.badges();
            NametagBadges.Badge badge = NametagBadges.badge(id);
            if (badge == null) {
               if (badges.isEmpty()) {
                  VentiChat.send(Component.literal("You have no badges yet. Make one on the Nametag Badges page: ").append(ChatCommands.suggest(p + "gui")));
               } else {
                  VentiChat.send(Component.literal("You have no badge called \"" + id + "\". Yours: ").withStyle(VentiChat.color(VentiChat.RED)).append(choices(p + "badge give " + who + " ", badges)));
               }

               return;
            }

            if (!Friends.validName(who)) {
               VentiChat.error("\"" + who + "\" isn't a valid player name.");
               return;
            }

            VentiChat.send(Component.literal(NametagBadges.give(who, badge) + " Only you see it.").withStyle(VentiChat.color(VentiChat.GREEN)));
            offHint(p);
         }
         case "remove", "del", "delete", "rm", "take" -> {
            if (who == null) {
               usage(p + "badge remove <player>");
               return;
            }

            NametagBadges.Holder removed = NametagBadges.remove(who);
            if (removed == null) {
               VentiChat.error(who + " doesn't have a badge.");
            } else {
               VentiChat.send(Component.literal("Removed the " + removed.badge + " badge from ").append(name(removed.name)).append(Component.literal(".")));
            }
         }
         case "list", "ls" -> {
            list();
            offHint(p);
         }
         default -> usage(p + "badge <give|remove|list> [player] [badge]");
      }
   }

   private static String joined(CommandLine line) {
      List<String> args = line.args();
      if (args.size() < 3) {
         return null;
      }

      return String.join(" ", args.subList(2, args.size()));
   }

   private static void list() {
      List<NametagBadges.Badge> badges = NametagBadges.badges();
      if (badges.isEmpty()) {
         VentiChat.send(Component.literal("Your badges: none yet."));
         return;
      }

      VentiChat.send(Component.literal("Your badges (" + badges.size() + ")").withStyle(VentiChat.color(VentiChat.accentLight())));
      for (NametagBadges.Badge badge : badges) {
         List<String> names = new ArrayList<>();
         for (NametagBadges.Holder holder : NametagBadges.holders()) {
            if (holder.badge.equalsIgnoreCase(badge.name)) {
               names.add(holder.name);
            }
         }

         MutableComponent row = Component.literal("  ").append(name(badge.name));
         row.append(Component.literal("  " + (badge.file.isBlank() ? "no picture" : badge.file)).withStyle(VentiChat.color(VentiChat.MUTED)));
         row.append(Component.literal(names.isEmpty() ? "  nobody" : "  " + String.join(", ", names)).withStyle(VentiChat.color(names.isEmpty() ? VentiChat.MUTED : 0xE6E4EE)));
         Mc.chatMessage(row);
      }
   }

   private static void offHint(String p) {
      NametagBadgesModule module = NametagBadgesModule.get();
      if (module != null && !module.isEnabled()) {
         VentiChat.send(Component.literal("Nametag Badges is off, so they don't show yet. ").withStyle(VentiChat.color(VentiChat.MUTED)).append(ChatCommands.suggest(p + "toggle nametag-badges on")));
      }
   }

   private static MutableComponent choices(String command, List<NametagBadges.Badge> badges) {
      MutableComponent out = Component.empty();
      for (int i = 0; i < badges.size(); i++) {
         if (i > 0) {
            out.append(Component.literal(", ").withStyle(VentiChat.color(VentiChat.MUTED)));
         }

         out.append(ChatCommands.suggest(command + quoted(badges.get(i).name), badges.get(i).name));
      }

      return out;
   }

   private static String quoted(String name) {
      return name.indexOf(' ') >= 0 ? "\"" + name + "\"" : name;
   }

   private static MutableComponent name(String name) {
      return Component.literal(name).withStyle(VentiChat.color(VentiChat.accentLight()));
   }

   private static void usage(String usage) {
      VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED)).append(ChatCommands.suggest(usage)));
   }
}
