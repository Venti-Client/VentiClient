package dev.venti.mixin.ranks;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.venti.modules.friends.RankDisplay;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class RanksAvatarRendererMixin {
   @Inject(
      method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
      at = @At("TAIL"),
      require = 0
   )
   private void venti$rankNametag(Avatar entity, AvatarRenderState state, float tickProgress, CallbackInfo ci) {
      if (state.nameTag != null && !dev.venti.modules.view.NametagsModule.active() && entity instanceof AbstractClientPlayer player) {
         try {
            state.nameTag = RankDisplay.nametag(player, state.nameTag);
         } catch (RuntimeException ignored) {
         }
      }
   }

   @ModifyReturnValue(method = "shouldShowName(Lnet/minecraft/world/entity/Avatar;D)Z", at = @At("RETURN"), require = 0)
   private boolean venti$ownRankNametag(boolean original, Avatar entity) {
      if (original) {
         return true;
      }

      try {
         return RankDisplay.showOwnNametag(entity);
      } catch (RuntimeException e) {
         return false;
      }
   }
}
