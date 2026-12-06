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
      return StaffHelperModule.highlightChatLine(((GuiMessage)(Object)this).content(), text);
   }
}
