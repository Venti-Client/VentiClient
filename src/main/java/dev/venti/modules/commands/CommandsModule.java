package dev.venti.modules.commands;

import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.StringSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.util.VentiChat;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;

/**
 * Chat commands that start with a prefix ("-toggle zoom") and never leave your client, plus the look of every Venti
 * chat line (the "[Venti Client]" prefix, its colours and font). With the module off, "-" messages are sent as normal
 * chat; the chat style still applies.
 */
public final class CommandsModule extends Module {
   private final StringSetting prefix = this.add("prefix", new StringSetting("Prefix", CommandLine.DEFAULT_PREFIX));
   private final BooleanSetting toggleMessages = this.add("toggle-messages", new BooleanSetting("Toggle Messages", true));
   private final StringSetting prefixText = this.add("prefix-text", new StringSetting("Prefix Text", "Venti Client"));
   private final ModeSetting prefixStyle = this.add("prefix-style", new ModeSetting("Prefix Style", "Gradient", "Gradient", "Theme Accent", "Solid", "Rainbow"));
   private final ColorSetting colorFrom = this.add("prefix-color", new ColorSetting("Prefix Color", 0xFF000000 | VentiChat.VIOLET));
   private final ColorSetting colorTo = this.add("gradient-end", new ColorSetting("Gradient End", 0xFF000000 | VentiChat.LAVENDER));
   private final ModeSetting brackets = this.add("brackets", new ModeSetting("Brackets", "[ ]", "[ ]", "< >", "« »", "Arrow »", "None"));
   private final ColorSetting bracketColor = this.add("bracket-color", new ColorSetting("Bracket Color", 0xFF000000 | VentiChat.MUTED));
   private final BooleanSetting bold = this.add("bold", new BooleanSetting("Bold Prefix", true));
   private final ModeSetting font = this.add("font", new ModeSetting("Chat Font", "Geist", VentiChat.FONTS));
   private final ModeSetting fontScope = this.add("font-scope", new ModeSetting("Font Applies To", "Prefix", "Prefix", "Whole Message"));
   private final ColorSetting messageColor = this.add("message-color", new ColorSetting("Message Color", 0xFFE4E0F5));

   public CommandsModule() {
      super(
         "commands",
         "Commands",
         "Type -help in chat. Messages starting with the prefix run Venti commands and are never sent to the server. The chat style here applies to every Venti message.",
         ModuleCategory.MISC,
         true
      );
      this.add("preview", new ActionSetting("Show Preview", CommandsModule::preview));
      this.colorFrom.visibleWhen(() -> this.prefixStyle.is("Gradient") || this.prefixStyle.is("Solid"));
      this.colorTo.visibleWhen(() -> this.prefixStyle.is("Gradient"));
      this.bracketColor.visibleWhen(() -> !this.brackets.is("None"));
      this.fontScope.visibleWhen(() -> !this.font.is("Minecraft"));
      ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
         CommandsModule module = get();
         if (module == null || !module.isEnabled() || ChatCommands.sendingRaw()) {
            return true;
         }

         String p = module.prefix();
         if (!CommandLine.isCommand(message, p)) {
            return true;
         }

         try {
            ChatCommands.run(module, message.substring(p.length()));
         } catch (RuntimeException e) {
            LOGGER.error("[Venti] Command failed: {}", message, e);
            VentiChat.error("That command failed: " + e.getClass().getSimpleName());
         }

         return false;
      });
   }

   public static CommandsModule get() {
      return Modules.get(CommandsModule.class);
   }

   private static void preview() {
      VentiChat.info("This is how Venti messages look.");
      CommandsModule module = get();
      if (module != null) {
         VentiChat.toggled("Waypoints", true);
         VentiChat.error("Unknown command " + module.prefix() + "tgole. Did you mean " + module.prefix() + "toggle?");
      }
   }

   /** The command prefix in use (the setting, or "-" when the setting isn't a valid prefix). */
   public String prefix() {
      return CommandLine.sanitizePrefix(this.prefix.get());
   }

   /** Whether "-" commands are handled now (for tab completion). */
   public boolean commandsActive() {
      return this.isEnabled();
   }

   public boolean toggleMessages() {
      return this.toggleMessages.get();
   }

   public String prefixText() {
      String text = this.prefixText.get().strip();
      return text.isEmpty() ? "Venti Client" : text;
   }

   public String prefixStyle() {
      return this.prefixStyle.get();
   }

   public int colorFrom() {
      return this.colorFrom.argb() & 0xFFFFFF;
   }

   public int colorTo() {
      return this.colorTo.argb() & 0xFFFFFF;
   }

   /** One of "[ ]", "⟨ ⟩", "« »", "» Arrow", "None" (the chat characters, whatever the menu label). */
   public String bracketStyle() {
      return switch (this.brackets.get()) {
         case "< >" -> "⟨ ⟩";
         case "Arrow »" -> "» Arrow";
         default -> this.brackets.get();
      };
   }

   public int bracketColor() {
      return this.bracketColor.argb() & 0xFFFFFF;
   }

   public boolean boldPrefix() {
      return this.bold.get();
   }

   /** Index into {@link VentiChat#FONTS}; 0 is Minecraft's font. */
   public int fontIndex() {
      String chosen = this.font.get();
      for (int i = 0; i < VentiChat.FONTS.length; i++) {
         if (VentiChat.FONTS[i].equals(chosen)) {
            return i;
         }
      }

      return 0;
   }

   public boolean fontOnWholeMessage() {
      return this.fontScope.is("Whole Message");
   }

   public int messageColor() {
      return this.messageColor.argb() & 0xFFFFFF;
   }
}
