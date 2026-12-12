package dev.venti.mixin.view;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.venti.module.Modules;
import dev.venti.modules.view.HideArmorModule;
import dev.venti.modules.view.NametagState;
import dev.venti.modules.view.NametagsModule;
import dev.venti.modules.view.SkinChangeModule;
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
public abstract class ViewPlayerRendererMixin {
   @Inject(
      method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
      at = @At("TAIL")
   )
   private void venti$updateState(Avatar entity, AvatarRenderState state, float tickProgress, CallbackInfo ci) {
      SkinChangeModule skins = Modules.get(SkinChangeModule.class);
      if (skins != null && skins.isEnabled()) {
         state.skin = skins.skinFor(state.id, state.skin);
      }

      if (entity instanceof AbstractClientPlayer player) {
         NametagsModule.Tag tag = NametagsModule.capture(player, state, tickProgress);
         ((NametagState)state).venti$setNametag(tag);
         if (tag != null) {
            NametagsModule.takeName(tag, player, state);
         }

         HideArmorModule.strip(player, state);
      }
   }

   @Inject(
      //? if >=26.1 {
      method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
      //?} else {
      /*method = "submitNameTag(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
      *///?}
      at = @At("HEAD"),
      cancellable = true
   )
   private void venti$nametag(AvatarRenderState state, PoseStack matrices, SubmitNodeCollector queue, CameraRenderState cameraState, CallbackInfo ci) {
      if (!NametagsModule.active()) {
         return;
      }

      NametagsModule.Tag tag = ((NametagState)state).venti$nametag();
      if (tag == null) {
         return;
      }

      ci.cancel();
      if (tag.visible()) {
         NametagsModule.render(state, tag, matrices, queue, cameraState);
      }
   }
}
