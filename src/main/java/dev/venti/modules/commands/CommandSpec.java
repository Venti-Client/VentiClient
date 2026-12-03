package dev.venti.modules.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The list of Venti chat commands: names, aliases, usage, and what each argument is (for help and tab completion).
 * Plain Java, checked outside the game; {@link ChatCommands} runs them.
 */
public record CommandSpec(String name, List<String> aliases, String args, String description, List<Arg> argKinds) {
   /** What an argument position takes, for tab completion. */
   public enum Arg {
      MODULE,
      KEY,
      CATEGORY,
      COMMAND,
      ON_OFF,
      TEXT,
      /** "-friend" sub-command: add, remove, list, clear. */
      FRIEND_ACTION,
      /** A player for "-friend add" (online names) or a friend for "-friend remove". */
      FRIEND_NAME,
      /** A player in the tab list (friends first), for "-w". */
      PLAYER,
      /** "-party" sub-command: add, remove, list, clear, friends. */
      PARTY_ACTION,
      /** A player for "-party add" (online names) or a member for "-party remove". */
      PARTY_NAME
   }

   /** The "-friend" sub-commands offered by tab completion ("del" also works for remove). */
   public static final List<String> FRIEND_ACTIONS = List.of("add", "remove", "list", "clear");
   /** The "-party" sub-commands offered by tab completion. */
   public static final List<String> PARTY_ACTIONS = List.of("add", "remove", "list", "clear", "friends");

   public static final List<CommandSpec> ALL = List.of(
      new CommandSpec("help", List.of("h", "?", "commands"), "[command]", "Lists the commands, or explains one.", List.of(Arg.COMMAND)),
      new CommandSpec("toggle", List.of("t"), "<module> [on|off]", "Turns a module on or off.", List.of(Arg.MODULE, Arg.ON_OFF)),
      new CommandSpec("bind", List.of("b"), "<module> <key|none>", "Sets a module's toggle key (R, F6, RSHIFT, KP1...).", List.of(Arg.MODULE, Arg.KEY)),
      new CommandSpec("unbind", List.of("ub"), "<module>", "Removes a module's toggle key.", List.of(Arg.MODULE)),
      new CommandSpec("binds", List.of("keys"), "", "Lists the modules that have a key.", List.of()),
      new CommandSpec("modules", List.of("mods", "list"), "[category]", "Lists modules and whether they're on.", List.of(Arg.CATEGORY)),
      new CommandSpec("gui", List.of("menu", "clickgui"), "", "Opens the Venti menu.", List.of()),
      new CommandSpec("ping", List.of("ms"), "", "Shows your ping from the player list.", List.of()),
      new CommandSpec("fps", List.of(), "", "Shows your current FPS.", List.of()),
      new CommandSpec("coords", List.of("xyz", "pos"), "", "Copies your coordinates (Copy Coords format).", List.of()),
      new CommandSpec("clear", List.of("cls"), "", "Clears your chat window (only for you).", List.of()),
      new CommandSpec("reload", List.of("rl"), "", "Reloads Custom Sky and Custom Totem pictures and resource packs.", List.of()),
      new CommandSpec("friend", List.of("f", "friends"), "<add|remove|list|clear> [name]", "Adds or removes friends (Friends module).", List.of(Arg.FRIEND_ACTION, Arg.FRIEND_NAME)),
      new CommandSpec("whisper", List.of("w", "msg", "tell"), "<player> <message>", "Sends a private message with the server's /msg (Party & Whispers).", List.of(Arg.PLAYER, Arg.TEXT)),
      new CommandSpec("reply", List.of("r"), "<message>", "Replies to the last player who whispered you.", List.of(Arg.TEXT)),
      new CommandSpec("party", List.of("p"), "<add|remove|list|clear|friends> [name]", "Manages your party list (online friends: friends).", List.of(Arg.PARTY_ACTION, Arg.PARTY_NAME)),
      new CommandSpec("partychat", List.of("pc"), "[message|on|off]", "Whispers each online party member; alone, toggles Party Chat Mode.", List.of(Arg.TEXT)),
      new CommandSpec("say", List.of("chat"), "<message>", "Sends a message as normal chat, even one starting with the prefix.", List.of(Arg.TEXT))
   );

   public String usage(String prefix) {
      return prefix + this.name + (this.args.isEmpty() ? "" : " " + this.args);
   }

   public boolean matches(String typed) {
      String t = typed.toLowerCase(Locale.ROOT);
      return this.name.equals(t) || this.aliases.contains(t);
   }

   public static CommandSpec find(String typed) {
      for (CommandSpec spec : ALL) {
         if (spec.matches(typed)) {
            return spec;
         }
      }

      return null;
   }

   /** Closest command name for a typo, or null. */
   public static CommandSpec closest(String typed) {
      NameMatcher.Result<CommandSpec> r = NameMatcher.find(typed, ALL, CommandSpec::name, CommandSpec::name);
      return r.match() != null ? r.match() : r.suggestion();
   }

   /**
    * Tab completion candidates for the word under the cursor. {@code body} is the text after the prefix up to the
    * cursor; the result is filtered to entries that start with the typed part of the word.
    */
   public static List<String> complete(String body, List<String> modules, List<String> categories) {
      return complete(body, modules, categories, List.of(), List.of());
   }

   /**
    * Like {@link #complete(String, List, List)}, with the names "-friend" offers: {@code players} (online, for add)
    * and {@code friends} (for remove).
    */
   public static List<String> complete(String body, List<String> modules, List<String> categories, List<String> players, List<String> friends) {
      return complete(body, modules, categories, players, friends, List.of());
   }

   /**
    * Like {@link #complete(String, List, List, List, List)}, with the party members "-party remove" offers. "-w" and
    * "-party add" offer {@code players} in the order given (callers put online friends first).
    */
   public static List<String> complete(String body, List<String> modules, List<String> categories, List<String> players, List<String> friends, List<String> party) {
      int[] word = CommandLine.currentWord(body);
      String typed = body.substring(word[0]);
      String typedNorm = NameMatcher.normalize(typed);
      List<String> pool = new ArrayList<>();
      if (word[1] == 0) {
         for (CommandSpec spec : ALL) {
            pool.add(spec.name);
         }
      } else {
         List<String> words = CommandLine.tokenize(body.substring(0, word[0]));
         CommandSpec spec = words.isEmpty() ? null : find(words.get(0));
         int index = word[1] - 1;
         if (spec != null && index < spec.argKinds.size()) {
            switch (spec.argKinds.get(index)) {
               case MODULE -> pool.addAll(modules);
               case KEY -> pool.addAll(KeyNames.all());
               case CATEGORY -> pool.addAll(categories);
               case COMMAND -> ALL.forEach(each -> pool.add(each.name));
               case ON_OFF -> pool.addAll(List.of("on", "off"));
               case TEXT -> {
               }
               case FRIEND_ACTION -> pool.addAll(FRIEND_ACTIONS);
               case FRIEND_NAME -> {
                  String action = words.size() > 1 ? words.get(1).toLowerCase(Locale.ROOT) : "";
                  if (action.equals("add")) {
                     for (String player : players) {
                        if (!containsIgnoreCase(friends, player)) {
                           pool.add(player);
                        }
                     }
                  } else if (action.equals("remove") || action.equals("del")) {
                     pool.addAll(friends);
                  }
               }
               case PLAYER -> pool.addAll(players);
               case PARTY_ACTION -> pool.addAll(PARTY_ACTIONS);
               case PARTY_NAME -> {
                  String action = words.size() > 1 ? words.get(1).toLowerCase(Locale.ROOT) : "";
                  if (action.equals("add")) {
                     for (String player : players) {
                        if (!containsIgnoreCase(party, player)) {
                           pool.add(player);
                        }
                     }
                  } else if (action.equals("remove") || action.equals("del")) {
                     pool.addAll(party);
                  }
               }
            }
         }
      }

      List<String> out = new ArrayList<>();
      for (String candidate : pool) {
         if (NameMatcher.normalize(candidate).startsWith(typedNorm) && !candidate.equalsIgnoreCase(typed)) {
            out.add(candidate);
         }
      }

      return out;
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
