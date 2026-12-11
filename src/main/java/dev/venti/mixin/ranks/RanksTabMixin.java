package dev.venti.mixin.ranks;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.venti.modules.friends.RankDisplay;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerTabOverlay.class)
public abstract class RanksTabMixin {
   @ModifyReturnValue(method = "getNameForDisplay(Lnet/minecraft/client/multiplayer/PlayerInfo;)Lnet/minecraft/network/chat/Component;", at = @At("RETURN"), require = 0)
   private Component venti$rankTab(Component original, PlayerInfo info) {
      try {
         return RankDisplay.tab(info, original);
      } catch (RuntimeException e) {
         return original;
      }
   }
}
