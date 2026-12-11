package dev.venti.modules.friends;

import dev.venti.compat.Mc;
import dev.venti.modules.commands.ChatCommands;
import dev.venti.modules.commands.CommandLine;
import dev.venti.modules.commands.CommandSpec;
import dev.venti.util.SafeChat;
import dev.venti.util.VentiChat;
import dev.venti.util.VentiRanks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

@Environment(EnvType.CLIENT)
public final class RankCommands {
   private static final List<String> RANK_ACTIONS = List.of("give", "remove", "list", "info");
   private static final List<String> CRANK_ACTIONS = List.of("give", "remove", "list");

   private RankCommands() {
   }

   public static List<String> complete(CommandSpec.Arg kind, String action, List<String> players) {
      String a = action == null ? "" : action.toLowerCase(Locale.ROOT);
      List<String> out = new ArrayList<>();
      switch (kind) {
         case RANK_ACTION -> out.addAll(RANK_ACTIONS);
         case CRANK_ACTION -> out.addAll(CRANK_ACTIONS);
         case RANK_PLAYER -> {
            if (a.equals("give")) {
               out.addAll(players);
            } else if (a.equals("remove")) {
               out.addAll(VentiRanks.holderNames());
            } else if (a.equals("info")) {
               out.addAll(VentiRanks.holderNames());
               for (String p : players) {
                  if (!containsIgnoreCase(out, p)) {
                     out.add(p);
                  }
               }
            }
         }
         case RANK_ID -> {
            if (a.equals("give")) {
               for (VentiRanks.Rank r : VentiRanks.ranks()) {
                  out.add(r.id);
               }
            }
         }
         case CRANK_PLAYER -> {
            if (a.equals("give")) {
               out.addAll(players);
            } else if (a.equals("remove")) {
               out.addAll(CustomRanks.names());
            }
         }
         case CRANK_ID -> {
            if (a.equals("give")) {
               out.addAll(CustomRanks.rankIds());
            }
         }
         default -> {
         }
      }

      return out;
   }

   public static void run(String p, CommandSpec spec, CommandLine line) {
      SafeChat.run("Venti Ranks", () -> {
         if (spec.name().equals("crank")) {
            crank(p, line);
         } else {
            rank(p, line);
         }
      });
   }

   private static void rank(String p, CommandLine line) {
      if (!VentiRanks.isOwner()) {
         VentiChat.error("Only the Venti Client owner can give ranks. Make your own private ones with Custom Ranks: " + p + "crank");
         return;
      }

      VentiRanksModule module = VentiRanksModule.get();
      String action = line.arg(0) == null ? "" : line.arg(0).toLowerCase(Locale.ROOT);
      String who = line.arg(1);
      switch (action) {
         case "give", "set", "add" -> {
            String id = line.arg(2) == null ? null : line.arg(2).toLowerCase(Locale.ROOT);
            if (who == null || id == null) {
               usage(p + "rank give <player> <rank>");
               return;
            }

            VentiRanks.Rank rank = VentiRanks.rank(id);
            if (rank == null) {
               VentiChat.send(Component.literal("There's no rank called \"" + id + "\". Ranks: ").withStyle(VentiChat.color(VentiChat.RED)).append(rankChoices(p + "rank give " + who + " ", VentiRanks.ranks())));
               return;
            }

            String key = VentiRanks.normalizeKey(who);
            if (VentiRanks.isUuid(key)) {
               given(module.giveNow(key, null, rank.id), rank, key);
               return;
            }

            if (!Friends.validName(who)) {
               VentiChat.error("\"" + who + "\" isn't a valid player name.");
               return;
            }

            VentiChat.send(Component.literal("Looking up " + who + "...").withStyle(VentiChat.color(VentiChat.MUTED)));
            VentiRanks.lookup(who).thenAccept(found -> Minecraft.getInstance().execute(() -> SafeChat.run("Venti Ranks", () -> {
               if (found == null) {
                  VentiChat.error("Couldn't find a Minecraft account called " + who + ".");
               } else {
                  given(module.giveNow(found[0], found[1], rank.id), rank, found[1]);
               }
            })));
         }
         case "remove", "del", "delete", "rm", "take" -> {
            if (who == null) {
               usage(p + "rank remove <player>");
               return;
            }

            VentiRanks.Holder removed = module.removeNow(who);
            if (removed == null) {
               VentiChat.error(who + " doesn't have a Venti rank.");
               return;
            }

            VentiChat.send(Component.literal("Removed the " + removed.rank + " rank from ").append(name(removed.name != null ? removed.name : removed.key)).append(Component.literal(".")));
            publishHint(module);
         }
         case "list", "ls" -> list(VentiRanks.ranks(), VentiRanks.holders(), "Venti ranks");
         case "info", "who" -> {
            if (who == null) {
               usage(p + "rank info <player>");
               return;
            }

            info(who);
         }
         default -> usage(p + "rank <give|remove|list|info> [player] [rank]");
      }
   }

   private static void given(String result, VentiRanks.Rank rank, String shown) {
      VentiChat.send(VentiRanks.tag(rank).append(name(shown)).append(Component.literal("  " + result).withStyle(VentiChat.color(VentiChat.GREEN))));
      publishHint(VentiRanksModule.get());
   }

   private static void publishHint(VentiRanksModule module) {
      String json = module.publishJson();
      MutableComponent copy = Component.literal("[Copy ranks.json]").withStyle(
         Style.EMPTY
            .withColor(TextColor.fromRgb(VentiChat.accentLight()))
            .withBold(true)
            .withClickEvent(new ClickEvent.CopyToClipboard(json))
            .withHoverEvent(new HoverEvent.ShowText(Component.literal("Copies the whole ranks list, ready to paste into ranks.json on GitHub")))
      );
      VentiChat.send(
         Component.literal("Saved to your local ranks.json, so you see it now. To show it to every Venti user, put it in ranks.json in the VentiClient GitHub repo: ")
            .withStyle(VentiChat.color(VentiChat.MUTED))
            .append(copy)
      );
   }

   private static void info(String who) {
      VentiRanks.Holder holder = VentiRanks.holder(who);
      VentiRanks.Rank rank = holder != null ? VentiRanks.rank(holder.rank) : VentiRanks.of(who);
      VentiRanks.Rank custom = CustomRanks.of(who);
      if (rank == null && custom == null) {
         VentiChat.send(name(who).append(Component.literal(" has no Venti rank.").withStyle(VentiChat.color(VentiChat.MUTED))));
         return;
      }

      MutableComponent msg = name(holder != null && holder.name != null ? holder.name : who).append(Component.literal(": "));
      if (rank != null) {
         msg.append(VentiRanks.tag(rank)).append(Component.literal("(" + rank.id + ", \"" + rank.title + "\")").withStyle(VentiChat.color(VentiChat.MUTED)));
      } else {
         msg.append(Component.literal("no Venti rank").withStyle(VentiChat.color(VentiChat.MUTED)));
      }

      if (holder != null && VentiRanks.isUuid(holder.key)) {
         msg.append(Component.literal("  UUID " + holder.key).withStyle(VentiChat.color(VentiChat.MUTED).withClickEvent(new ClickEvent.CopyToClipboard(holder.key))
            .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to copy")))));
      }

      if (custom != null) {
         msg.append(Component.literal("  Custom: ").withStyle(VentiChat.color(VentiChat.MUTED))).append(VentiRanks.tag(custom));
      }

      VentiChat.send(msg);
   }

   private static void crank(String p, CommandLine line) {
      CustomRanksModule module = CustomRanksModule.get();
      if (module == null) {
         return;
      }

      String action = line.arg(0) == null ? "" : line.arg(0).toLowerCase(Locale.ROOT);
      String who = line.arg(1);
      switch (action) {
         case "give", "set", "add" -> {
            String id = line.arg(2) == null ? null : line.arg(2).toLowerCase(Locale.ROOT);
            if (who == null || id == null) {
               usage(p + "crank give <player> <rank>");
               return;
            }

            List<VentiRanks.Rank> ranks = CustomRanks.ranks();
            VentiRanks.Rank rank = null;
            for (VentiRanks.Rank r : ranks) {
               if (r.id.equals(id)) {
                  rank = r;
               }
            }

            if (rank == null) {
               if (ranks.isEmpty()) {
                  VentiChat.send(Component.literal("You have no custom ranks yet. Make one on the Custom Ranks page: ").append(ChatCommands.suggest(p + "gui")));
               } else {
                  VentiChat.send(Component.literal("You have no custom rank called \"" + id + "\". Yours: ").withStyle(VentiChat.color(VentiChat.RED)).append(rankChoices(p + "crank give " + who + " ", ranks)));
               }

               return;
            }

            if (!Friends.validName(who)) {
               VentiChat.error("\"" + who + "\" isn't a valid player name.");
               return;
            }

            String result = module.giveNow(who, rank.id);
            VentiChat.send(VentiRanks.tag(rank).append(name(who)).append(Component.literal("  " + result + " Only you see it.").withStyle(VentiChat.color(VentiChat.GREEN))));
            offHint(p, module);
         }
         case "remove", "del", "delete", "rm", "take" -> {
            if (who == null) {
               usage(p + "crank remove <player>");
               return;
            }

            VentiRanks.Holder removed = module.removeNow(who);
            if (removed == null) {
               VentiChat.error(who + " doesn't have a custom rank.");
            } else {
               VentiChat.send(Component.literal("Removed your " + removed.rank + " custom rank from ").append(name(removed.name != null ? removed.name : removed.key)).append(Component.literal(".")));
            }
         }
         case "list", "ls" -> {
            list(CustomRanks.ranks(), CustomRanks.holders(), "Your custom ranks");
            offHint(p, module);
         }
         default -> usage(p + "crank <give|remove|list> [player] [rank]");
      }
   }

   private static void offHint(String p, CustomRanksModule module) {
      if (!module.isEnabled()) {
         VentiChat.send(Component.literal("Custom Ranks is off, so they don't show yet. ").withStyle(VentiChat.color(VentiChat.MUTED)).append(ChatCommands.suggest(p + "toggle custom-ranks on")));
      }
   }

   private static void list(List<VentiRanks.Rank> ranks, List<VentiRanks.Holder> holders, String title) {
      if (ranks.isEmpty()) {
         VentiChat.send(Component.literal(title + ": none yet."));
         return;
      }

      VentiChat.send(Component.literal(title + " (" + ranks.size() + ")").withStyle(VentiChat.color(VentiChat.accentLight())));
      for (VentiRanks.Rank rank : ranks) {
         MutableComponent row = Component.literal("  ").append(VentiRanks.tag(rank));
         List<String> names = new ArrayList<>();
         for (VentiRanks.Holder h : holders) {
            if (h.rank.equals(rank.id)) {
               names.add(h.name != null ? h.name : h.key);
            }
         }

         row.append(Component.literal(rank.id).withStyle(VentiChat.color(VentiChat.MUTED).withHoverEvent(new HoverEvent.ShowText(Component.literal(rank.title)))));
         row.append(Component.literal(names.isEmpty() ? "  nobody" : "  " + String.join(", ", names)).withStyle(VentiChat.color(names.isEmpty() ? VentiChat.MUTED : 0xE6E4EE)));
         Mc.chatMessage(row);
      }
   }

   private static MutableComponent rankChoices(String command, List<VentiRanks.Rank> ranks) {
      MutableComponent out = Component.empty();
      for (int i = 0; i < ranks.size(); i++) {
         if (i > 0) {
            out.append(Component.literal(", ").withStyle(VentiChat.color(VentiChat.MUTED)));
         }

         out.append(ChatCommands.suggest(command + ranks.get(i).id, ranks.get(i).id));
      }

      return out;
   }

   private static MutableComponent name(String name) {
      return Component.literal(name).withStyle(VentiChat.color(VentiChat.accentLight()));
   }

   private static void usage(String usage) {
      VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED)).append(ChatCommands.suggest(usage)));
   }

   private static boolean containsIgnoreCase(List<String> list, String value) {
      for (String each : list) {
         if (each.equalsIgnoreCase(value)) {
            return true;
         }
      }

      return false;
   }
}
