package dev.venti.mixin;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.venti.modules.commands.ChatCommands;
import dev.venti.modules.commands.CommandLine;
import dev.venti.modules.commands.CommandSpec;
import dev.venti.modules.commands.CommandsModule;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tab completion for Venti's "-" chat commands: command names, module ids, key names and categories, shown in the
 * same suggestion list Minecraft uses for "/" commands.
 */
@Mixin(CommandSuggestions.class)
public abstract class ChatCommandSuggestionsMixin {
   @Shadow
   @Final
   Minecraft minecraft;
   @Shadow
   @Final
   EditBox input;
   @Shadow
   @Final
   private List<FormattedCharSequence> commandUsage;
   @Shadow
   private CompletableFuture<Suggestions> pendingSuggestions;
   @Shadow
   private CommandSuggestions.SuggestionsList suggestions;
   @Shadow
   private boolean allowSuggestions;
   @Shadow
   boolean keepSuggestions;

   @Shadow
   public abstract void showSuggestions(boolean narrateFirstSuggestion);

   @Inject(method = "updateCommandInfo", at = @At("HEAD"), cancellable = true)
   private void venti$dashCommands(CallbackInfo ci) {
      CommandsModule module = CommandsModule.get();
      if (module == null || !module.commandsActive()) {
         return;
      }

      String prefix = module.prefix();
      String text = this.input.getValue();
      int cursor = Math.min(this.input.getCursorPosition(), text.length());
      String typed = text.substring(0, cursor);
      // Only "-" alone or "-" followed by a letter is a Venti command; "-_-" stays ordinary chat.
      if (!typed.startsWith(prefix) || !(typed.equals(prefix) || CommandLine.isCommand(typed, prefix))) {
         return;
      }

      ci.cancel();
      this.commandUsage.clear();
      if (this.keepSuggestions) {
         return;
      }

      this.input.setSuggestion(null);
      this.suggestions = null;
      String body = typed.substring(prefix.length());
      List<String> candidates = CommandSpec.complete(
         body,
         ChatCommands.moduleIds(),
         ChatCommands.categoryNames(),
         dev.venti.modules.party.PartyModule.playersFriendsFirst(),
         dev.venti.modules.friends.Friends.names(),
         dev.venti.modules.party.Party.names()
      );
      SuggestionsBuilder builder = new SuggestionsBuilder(typed, prefix.length() + CommandLine.currentWord(body)[0]);
      candidates.forEach(builder::suggest);
      this.pendingSuggestions = CompletableFuture.completedFuture(builder.build());
      // Chat opened by the "-" key holds suggestions back while the box still shows just the prefix; show the
      // command list right away there, the way "/" lists commands as soon as it is typed.
      boolean justPrefix = typed.equals(prefix);
      if ((this.allowSuggestions || justPrefix) && !candidates.isEmpty() && this.minecraft.options.autoSuggestions().get()) {
         this.showSuggestions(false);
      }
   }
}
