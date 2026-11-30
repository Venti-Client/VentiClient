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
      TEXT
   }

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
}
