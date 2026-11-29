package dev.venti.mixin;

import dev.venti.modules.staff.StaffHelperModule;
//? if >=26.2 {
import net.minecraft.client.multiplayer.chat.GuiMessage;
//?} else {
/*import net.minecraft.client.GuiMessage;
*///?}
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Staff Helper: puts a red marker in front of chat lines it flagged (display only; the stored message is untouched). */
@Mixin(GuiMessage.class)
public abstract class StaffHighlightChatMixin {
   @ModifyArg(
      method = "splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"
      ),
      index = 0
   )
   private FormattedText venti$staffHighlight(FormattedText text) {
      // Looked up by this line's own message, so it works whichever other mixin rewrote the text first.
      return StaffHelperModule.highlightChatLine(((GuiMessage)(Object)this).content(), text);
   }
}
