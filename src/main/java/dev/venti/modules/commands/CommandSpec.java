package dev.venti.modules.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public record CommandSpec(String name, List<String> aliases, String args, String description, List<Arg> argKinds) {
   public enum Arg {
      MODULE,
      KEY,
      CATEGORY,
      COMMAND,
      ON_OFF,
      TEXT,
      FRIEND_ACTION,
      FRIEND_NAME,
      PLAYER,
      PARTY_ACTION,
      PARTY_NAME,
      AI_ACTION,
      RANK_ACTION,
      RANK_PLAYER,
      RANK_ID,
      CRANK_ACTION,
      CRANK_PLAYER,
      CRANK_ID,
      WORDS_ACTION,
      CONFIG_ACTION,
      CONFIG_NAME,
      FORMAT_ACTION,
      FORMAT_NAME,
      STATS_ACTION,
      BADGE_ACTION,
      BADGE_PLAYER,
      BADGE_ID,
      WAYPOINT_ACTION,
      WAYPOINT_NAME
   }

   public static final List<String> FRIEND_ACTIONS = List.of("add", "remove", "list", "clear");
   public static final List<String> PARTY_ACTIONS = List.of("add", "remove", "list", "clear", "friends");
   public static final List<String> CONFIG_ACTIONS = List.of("list", "save", "load", "delete");
   public static final List<String> FORMAT_ACTIONS = List.of("list", "load");
   public static final List<String> WAYPOINT_ACTIONS = List.of("share", "add", "remove", "list");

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
      new CommandSpec("whisper", List.of("w", "msg", "tell"), "<player> <message>", "Sends a private message with /minecraft:msg (Party & Whispers).", List.of(Arg.PLAYER, Arg.TEXT)),
      new CommandSpec("reply", List.of("r"), "<message>", "Replies to the last player who messaged you, the same way they did (server /msg or /minecraft:msg).", List.of(Arg.TEXT)),
      new CommandSpec("wreply", List.of("wr"), "<message>", "Replies with /minecraft:msg to the last player who messaged you that way.", List.of(Arg.TEXT)),
      new CommandSpec("party", List.of("p"), "<add|remove|list|clear|friends> [name]", "Manages your party list (online friends: friends).", List.of(Arg.PARTY_ACTION, Arg.PARTY_NAME)),
      new CommandSpec("partychat", List.of("pc"), "[message|on|off]", "Whispers each online party member; alone, toggles Party Chat Mode.", List.of(Arg.TEXT)),
      new CommandSpec("rank", List.of("ranks"), "<give|remove|list|info> [player] [rank]", "Gives or removes Venti ranks (owner only).", List.of(Arg.RANK_ACTION, Arg.RANK_PLAYER, Arg.RANK_ID)),
      new CommandSpec("crank", List.of("customrank"), "<give|remove|list> [player] [rank]", "Gives your private Custom Ranks to players (only you see them).", List.of(Arg.CRANK_ACTION, Arg.CRANK_PLAYER, Arg.CRANK_ID)),
      new CommandSpec("badge", List.of("badges"), "<give|remove|list> [player] [badge]", "Gives players your Nametag Badges pictures (only you see them).", List.of(Arg.BADGE_ACTION, Arg.BADGE_PLAYER, Arg.BADGE_ID)),
      new CommandSpec("config", List.of("cfg", "profile"), "<list|save|load|delete> [name]", "Saves or loads a config profile (all module settings, same as the Configs page).", List.of(Arg.CONFIG_ACTION, Arg.CONFIG_NAME)),
      new CommandSpec("format", List.of("fmt", "chatformat"), "<list|load> [preset]", "Lists chat format presets or switches to one (Chat Format).", List.of(Arg.FORMAT_ACTION, Arg.FORMAT_NAME)),
      new CommandSpec("waypoint", List.of("wp"), "<share|add|remove|list> [name]", "Puts your coordinates (or a waypoint's) in the chat box ready to send, or adds, removes and lists waypoints.", List.of(Arg.WAYPOINT_ACTION, Arg.WAYPOINT_NAME)),
      new CommandSpec("say", List.of("chat"), "<message>", "Sends a message as normal chat, even one starting with the prefix.", List.of(Arg.TEXT)),
      new CommandSpec("stats", List.of("session"), "[reset]", "Shows this session's kills, deaths, K/D and playtime, or resets them (Session Stats).", List.of(Arg.STATS_ACTION)),
      new CommandSpec("words", List.of("wordcount"), "[reset|word]", "Shows Word Counter totals, the top players for a word, or resets them.", List.of(Arg.WORDS_ACTION)),
      new CommandSpec("chess", List.of("ch"), "[move|new|black|undo|resign|moves|level]", "Opens the chess board, or plays a blind move against Venti (e4, Nf3, O-O).", List.of(Arg.TEXT)),
      new CommandSpec("bullying", List.of("bully"), "[on|off]", "Turns the Bullying roasts on or off.", List.of(Arg.ON_OFF)),
      new CommandSpec("ai", List.of(), "reset", "Sends /like something difficult with like 500 letters ??", List.of(Arg.AI_ACTION))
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

   public static CommandSpec closest(String typed) {
      NameMatcher.Result<CommandSpec> r = NameMatcher.find(typed, ALL, CommandSpec::name, CommandSpec::name);
      return r.match() != null ? r.match() : r.suggestion();
   }

   public static List<String> complete(String body, List<String> modules, List<String> categories) {
      return complete(body, modules, categories, List.of(), List.of());
   }

   public static List<String> complete(String body, List<String> modules, List<String> categories, List<String> players, List<String> friends) {
      return complete(body, modules, categories, players, friends, List.of());
   }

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
               case AI_ACTION -> pool.add("reset");
               case RANK_ACTION, RANK_PLAYER, RANK_ID, CRANK_ACTION, CRANK_PLAYER, CRANK_ID ->
                  pool.addAll(dev.venti.modules.friends.RankCommands.complete(spec.argKinds.get(index), words.size() > 1 ? words.get(1) : "", players));
               case STATS_ACTION -> pool.add("reset");
               case BADGE_ACTION, BADGE_PLAYER, BADGE_ID ->
                  pool.addAll(dev.venti.modules.view.BadgeCommands.complete(spec.argKinds.get(index), words.size() > 1 ? words.get(1) : "", players));
               case WORDS_ACTION -> pool.addAll(dev.venti.modules.misc.WordCounterModule.completions());
               case CONFIG_ACTION -> pool.addAll(CONFIG_ACTIONS);
               case FORMAT_ACTION -> pool.addAll(FORMAT_ACTIONS);
               case CONFIG_NAME -> {
                  String action = words.size() > 1 ? words.get(1).toLowerCase(Locale.ROOT) : "";
                  if (action.equals("load") || action.equals("delete") || action.equals("save")) {
                     dev.venti.gui.Profiles.names().forEach(name -> pool.add(quoted(name)));
                  }
               }
               case FORMAT_NAME -> {
                  String action = words.size() > 1 ? words.get(1).toLowerCase(Locale.ROOT) : "";
                  if (action.equals("load")) {
                     dev.venti.modules.chatformat.ChatPresets.freshNames().forEach(name -> pool.add(quoted(name)));
                  }
               }
               case WAYPOINT_ACTION -> pool.addAll(WAYPOINT_ACTIONS);
               case WAYPOINT_NAME -> {
                  String action = words.size() > 1 ? words.get(1).toLowerCase(Locale.ROOT) : "";
                  dev.venti.modules.waypoints.WaypointsModule wp = dev.venti.modules.waypoints.WaypointsModule.get();
                  if (wp != null && (action.equals("share") || action.equals("remove"))) {
                     pool.addAll(wp.names());
                  }
               }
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

   private static String quoted(String name) {
      return name.indexOf(' ') >= 0 ? "\"" + name + "\"" : name;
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
