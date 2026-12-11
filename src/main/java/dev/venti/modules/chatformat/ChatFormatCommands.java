package dev.venti.modules.chatformat;

import dev.venti.gui.Profiles;
import dev.venti.modules.commands.ChatCommands;
import dev.venti.modules.commands.CommandLine;
import dev.venti.modules.commands.CommandSpec;
import dev.venti.util.VentiChat;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class ChatFormatCommands {
   private static String armedDelete;
   private static long armedAt;

   private ChatFormatCommands() {
   }

   public static void run(String p, CommandSpec spec, CommandLine line) {
      String action = line.arg(0) == null ? "list" : line.arg(0).toLowerCase(Locale.ROOT);
      String name = name(line);
      if (spec.name().equals("config")) {
         config(p, action, name);
      } else {
         format(p, action, name);
      }
   }

   private static String name(CommandLine line) {
      String rest = line.rest();
      int space = rest.indexOf(' ');
      if (space < 0) {
         return "";
      }

      String name = rest.substring(space + 1).strip();
      if (name.length() >= 2 && (name.startsWith("\"") && name.endsWith("\"") || name.startsWith("'") && name.endsWith("'"))) {
         name = name.substring(1, name.length() - 1).strip();
      }

      return name;
   }

   private static String quoted(String name) {
      return name.indexOf(' ') >= 0 ? "\"" + name + "\"" : name;
   }

   private static void usage(String p, String text) {
      VentiChat.send(Component.literal("Usage: ").withStyle(VentiChat.color(VentiChat.RED)).append(ChatCommands.suggest(p + text)));
   }

   private static void config(String p, String action, String name) {
      switch (action) {
         case "list", "ls" -> {
            List<Profiles.Profile> profiles = Profiles.list();
            if (profiles.isEmpty()) {
               VentiChat.send(Component.literal("No config profiles yet. Save one with ").withStyle(VentiChat.color(VentiChat.MUTED)).append(ChatCommands.suggest(p + "config save ", p + "config save <name>")));
               return;
            }

            MutableComponent msg = Component.literal("Profiles (" + profiles.size() + "): ").withStyle(VentiChat.color(VentiChat.MUTED));
            for (int i = 0; i < profiles.size(); i++) {
               if (i > 0) {
                  msg.append(Component.literal(", ").withStyle(VentiChat.color(VentiChat.MUTED)));
               }

               String each = profiles.get(i).name();
               msg.append(ChatCommands.suggest(p + "config load " + quoted(each), each));
            }

            VentiChat.send(msg);
         }
         case "save" -> {
            if (name.isEmpty()) {
               usage(p, "config save <name>");
               return;
            }

            Profiles.Result result = Profiles.save(name);
            report(result);
         }
         case "load" -> {
            if (name.isEmpty()) {
               usage(p, "config load <name>");
               return;
            }

            String found = Profiles.find(name);
            if (found == null) {
               notFound(p, "No profile called \"" + name + "\".", "config");
               return;
            }

            report(Profiles.load(found));
         }
         case "delete", "del", "remove" -> {
            if (name.isEmpty()) {
               usage(p, "config delete <name>");
               return;
            }

            String found = Profiles.find(name);
            if (found == null) {
               notFound(p, "No profile called \"" + name + "\".", "config");
               return;
            }

            long now = System.currentTimeMillis();
            if (!found.equals(armedDelete) || now - armedAt > 6000L) {
               armedDelete = found;
               armedAt = now;
               VentiChat.send(Component.literal("Delete profile \"" + found + "\"? Run ").withStyle(VentiChat.color(VentiChat.MUTED))
                  .append(ChatCommands.suggest(p + "config delete " + quoted(found)))
                  .append(Component.literal(" again within 6 s to confirm.").withStyle(VentiChat.color(VentiChat.MUTED))));
               return;
            }

            armedDelete = null;
            report(Profiles.delete(found));
         }
         default -> usage(p, "config <list|save|load|delete> [name]");
      }
   }

   private static void report(Profiles.Result result) {
      if (result.ok()) {
         VentiChat.success(result.message());
      } else {
         VentiChat.error(result.message());
      }
   }

   private static void notFound(String p, String text, String command) {
      VentiChat.send(Component.literal(text).withStyle(VentiChat.color(VentiChat.RED)).append(Component.literal(" See ").withStyle(VentiChat.color(VentiChat.MUTED))).append(ChatCommands.suggest(p + command + " list")));
   }

   private static void format(String p, String action, String name) {
      ChatPresets.scan();
      switch (action) {
         case "list", "ls" -> {
            ChatFormatModule module = ChatFormatModule.get();
            ChatPresets.Preset current = module != null && module.isEnabled() ? ChatPresets.current() : null;
            MutableComponent msg = Component.literal("Chat formats: ").withStyle(VentiChat.color(VentiChat.MUTED));
            List<ChatPresets.Preset> all = ChatPresets.all();
            for (int i = 0; i < all.size(); i++) {
               ChatPresets.Preset each = all.get(i);
               if (i > 0) {
                  msg.append(Component.literal(", ").withStyle(VentiChat.color(VentiChat.MUTED)));
               }

               if (each == current) {
                  msg.append(Component.literal("✔ ").withStyle(VentiChat.color(VentiChat.GREEN)));
               }

               msg.append(ChatCommands.suggest(p + "format load " + quoted(each.name()), each.name() + (each.builtin() ? "" : "*")));
            }

            if (!ChatPresets.user().isEmpty()) {
               msg.append(Component.literal("  (* yours)").withStyle(VentiChat.color(VentiChat.MUTED)));
            }

            VentiChat.send(msg);
         }
         case "load", "set", "use" -> {
            if (name.isEmpty()) {
               usage(p, "format load <preset>");
               return;
            }

            ChatPresets.Preset preset = ChatPresets.find(name);
            if (preset == null) {
               notFound(p, "No chat format called \"" + name + "\".", "format");
               return;
            }

            load(preset);
            VentiChat.send(Component.literal("Chat format set to ").append(Component.literal(preset.name()).withStyle(VentiChat.color(VentiChat.accentLight()))).append(Component.literal(".")));
         }
         default -> usage(p, "format <list|load> [preset]");
      }
   }

   static void load(ChatPresets.Preset preset) {
      ChatPresets.apply(preset);
      ChatFormatModule module = ChatFormatModule.get();
      if (module != null && !module.isEnabled()) {
         module.setEnabled(true);
      }
   }
}
