//? if <26.1 {
/*package dev.venti.mixin.player;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.venti.modules.player.LowFireModule;
import dev.venti.modules.view.NoRenderModule;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ScreenEffectRenderer.class)
public abstract class PlayerLowFireMixin {
   @WrapOperation(
      method = "renderScreenEffect(ZFLnet/minecraft/client/renderer/SubmitNodeCollector;)V",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;renderFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V"
      )
   )
   private void venti$lowFire(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, Operation<Void> original) {
      LowFireModule module = LowFireModule.active();
      if (module == null || NoRenderModule.hideFireOverlay()) {
         original.call(pose, buffers, sprite);
         return;
      }

      pose.pushPose();
      try {
         module.shape(pose);
         original.call(pose, buffers, sprite);
      } finally {
         pose.popPose();
      }
   }

   @ModifyConstant(
      method = "renderFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V",
      constant = @Constant(floatValue = 0.9F)
   )
   private static float venti$lowFireAlpha(float alpha) {
      return LowFireModule.alpha(alpha);
   }
}
*///?}
