package dev.venti.modules.party;

import dev.venti.modules.commands.ChatCommands;
import dev.venti.modules.commands.CommandLine;
import dev.venti.modules.commands.CommandSpec;
import dev.venti.modules.friends.Friends;
import dev.venti.util.VentiChat;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

public final class PartyCommands {
   private static long clearAt;

   private PartyCommands() {
   }

   public static void run(String p, CommandSpec spec, CommandLine line) {
      PartyModule module = PartyModule.get();
      if (module == null || !module.isEnabled()) {
         VentiChat.send(Component.literal("Party & Whispers is off. ").withStyle(VentiChat.color(VentiChat.RED)).append(ChatCommands.suggest(p + "toggle party on")));
         return;
      }

      switch (spec.name()) {
         case "whisper" -> {
            String[] target = PartyText.splitTarget(line.rest());
            if (target == null) {
               usage(p, spec);
            } else if (!Friends.validName(target[0])) {
               VentiChat.error("\"" + target[0] + "\" isn't a valid player name.");
            } else {
               module.whisper(target[0], target[1], PartyModule.VANILLA_COMMAND);
            }
         }
         case "reply" -> {
            String to = module.lastWhisperer();
            if (line.rest().isEmpty()) {
               usage(p, spec);
            } else if (to == null) {
               VentiChat.error("Nobody has messaged you yet.");
            } else {
               module.whisper(to, line.rest(), module.lastWasVanilla() ? PartyModule.VANILLA_COMMAND : null);
            }
         }
         case "wreply" -> {
            String to = module.lastVanillaWhisperer();
            if (line.rest().isEmpty()) {
               usage(p, spec);
            } else if (to == null) {
               VentiChat.error("Nobody has messaged you with /minecraft:msg yet.");
            } else {
               module.whisper(to, line.rest(), PartyModule.VANILLA_COMMAND);
            }
         }
         case "partychat" -> {
            Boolean state = line.args().size() == 1 ? PartyText.onOff(line.arg(0)) : null;
            if (line.rest().isEmpty()) {
               module.setPartyMode(!module.partyMode());
            } else if (state != null) {
               module.setPartyMode(state);
            } else {
               module.partyChat(line.rest());
            }
         }
         case "party" -> party(p, spec, line);
         default -> usage(p, spec);
      }
   }

   private static void party(String p, CommandSpec spec, CommandLine line) {
      String action = line.arg(0) == null ? "" : line.arg(0).toLowerCase(Locale.ROOT);
      String name = line.arg(1);
      switch (action) {
         case "add", "a", "invite" -> {
            if (name == null) {
               VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED)).append(ChatCommands.suggest(p + "party add <name>")));
            } else if (!Friends.validName(name)) {
               VentiChat.error("\"" + name + "\" isn't a valid player name.");
            } else {
               String added = Party.add(name);
               if (added == null) {
                  VentiChat.send(member(Party.find(name)).append(Component.literal(" is already in your party.")));
               } else {
                  VentiChat.send(Component.literal("Added ").append(member(added)).append(Component.literal(" to your party" + (Party.isOnline(added) ? "." : " (not online now)."))));
               }
            }
         }
         case "remove", "del", "delete", "rm", "kick" -> {
            if (name == null) {
               VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED)).append(ChatCommands.suggest(p + "party remove <name>")));
            } else {
               String removed = Party.remove(name);
               if (removed == null) {
                  VentiChat.error(name + " isn't in your party.");
               } else {
                  VentiChat.send(Component.literal("Removed ").append(member(removed)).append(Component.literal(" from your party.")));
               }
            }
         }
         case "list", "ls", "" -> {
            List<String> all = Party.names();
            if (all.isEmpty()) {
               VentiChat.send(Component.literal("Your party is empty. ").append(ChatCommands.suggest(p + "party add <name>")));
               return;
            }

            int online = 0;
            MutableComponent names = Component.empty();
            for (int i = 0; i < all.size(); i++) {
               String each = all.get(i);
               if (i > 0) {
                  names.append(Component.literal(", ").withStyle(VentiChat.color(VentiChat.MUTED)));
               }

               boolean on = Party.isOnline(each);
               if (on) {
                  online++;
               }

               names.append(
                  Component.literal(each)
                     .withStyle(
                        Style.EMPTY.withColor(TextColor.fromRgb(on ? VentiChat.GREEN : VentiChat.MUTED))
                           .withHoverEvent(new HoverEvent.ShowText(Component.literal((on ? "Online. " : "Not online. ") + "Click to type " + p + "party remove " + each)))
                           .withClickEvent(new ClickEvent.SuggestCommand(p + "party remove " + each))
                     )
               );
            }

            VentiChat.send(Component.literal("Party (" + online + "/" + all.size() + " online): ").append(names));
         }
         case "clear" -> {
            int count = Party.size();
            if (count == 0) {
               VentiChat.info("Your party is already empty.");
               clearAt = 0L;
            } else if (System.nanoTime() - clearAt < 5_000_000_000L) {
               clearAt = 0L;
               int n = Party.clear();
               VentiChat.success("Cleared " + n + (n == 1 ? " party member." : " party members."));
            } else {
               clearAt = System.nanoTime();
               VentiChat.send(
                  Component.literal("This removes all " + count + (count == 1 ? " member" : " members") + ". Type ")
                     .append(ChatCommands.suggest(p + "party clear"))
                     .append(Component.literal(" again within 5 seconds to confirm."))
               );
            }
         }
         case "friends" -> {
            int added = 0;
            int online = 0;
            for (Friends.Entry e : Friends.all()) {
               if (Friends.isOnline(e)) {
                  online++;
                  if (Party.add(e.name()) != null) {
                     added++;
                  }
               }
            }

            if (online == 0) {
               VentiChat.info(Friends.all().isEmpty() ? "You have no friends added yet." : "None of your friends are online.");
            } else if (added == 0) {
               VentiChat.info("Your online friends are already in your party.");
            } else {
               VentiChat.success("Added " + added + (added == 1 ? " online friend" : " online friends") + " to your party.");
            }
         }
         default -> usage(p, spec);
      }
   }

   private static void usage(String p, CommandSpec spec) {
      VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED)).append(ChatCommands.suggest(spec.usage(p))));
   }

   private static MutableComponent member(String name) {
      return Component.literal(name).withStyle(VentiChat.color(VentiChat.accentLight()));
   }
}
