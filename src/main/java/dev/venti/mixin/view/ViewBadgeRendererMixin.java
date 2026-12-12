package dev.venti.mixin.view;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.venti.modules.view.BadgeState;
import dev.venti.modules.view.NametagBadgesModule;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//? if >=26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} else {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?}
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class ViewBadgeRendererMixin {
   @Inject(
      method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
      at = @At("TAIL")
   )
   private void venti$badgeState(Avatar entity, AvatarRenderState state, float tickProgress, CallbackInfo ci) {
      ((BadgeState)state).venti$setBadge(entity instanceof AbstractClientPlayer player ? NametagBadgesModule.badgeFor(player) : null);
   }

   @Inject(
      //? if >=26.1 {
      method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
      //?} else {
      /*method = "submitNameTag(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
      *///?}
      at = @At("HEAD")
   )
   private void venti$badge(AvatarRenderState state, PoseStack matrices, SubmitNodeCollector queue, CameraRenderState cameraState, CallbackInfo ci) {
      if (state.nameTag != null && ((BadgeState)state).venti$badge() != null) {
         NametagBadgesModule.submitVanilla(state, ((BadgeState)state).venti$badge(), matrices, queue, cameraState);
      }
   }
}
