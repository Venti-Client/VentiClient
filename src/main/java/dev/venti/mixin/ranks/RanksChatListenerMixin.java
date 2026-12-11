package dev.venti.mixin.ranks;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.authlib.GameProfile;
import dev.venti.modules.friends.RankDisplay;
import dev.venti.util.SafeChat;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChatListener.class)
public abstract class RanksChatListenerMixin {
   @ModifyArg(
      method = "showMessageToPlayer",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V"),
      index = 0,
      require = 0
   )
   private Component venti$rankTags(Component message, @Local(argsOnly = true) PlayerChatMessage signed, @Local(argsOnly = true) GameProfile sender) {
      return SafeChat.modify("Venti Ranks", message, () -> RankDisplay.chat(message, signed, sender));
   }
}
