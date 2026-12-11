//? if <26.1 {
/*package dev.venti.mixin.player;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.venti.modules.totem.SmallTotemModule;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ScreenEffectRenderer.class)
public abstract class PlayerSmallTotemPopMixin {
   private static final String ANIMATION =
      "renderItemActivationAnimation(Lcom/mojang/blaze3d/vertex/PoseStack;FLnet/minecraft/client/renderer/SubmitNodeCollector;)V";

   @WrapOperation(method = ANIMATION, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
   private void venti$smallTotemPopMove(PoseStack pose, float x, float y, float z, Operation<Void> original) {
      if (!SmallTotemModule.popActive()) {
         original.call(pose, x, y, z);
         return;
      }

      float[] at = SmallTotemModule.popOffset(x, y, z);
      original.call(pose, at[0], at[1], at[2]);
   }

   @WrapOperation(method = ANIMATION, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
   private void venti$smallTotemPopSize(PoseStack pose, float x, float y, float z, Operation<Void> original) {
      if (!SmallTotemModule.popActive()) {
         original.call(pose, x, y, z);
         return;
      }

      float k = SmallTotemModule.popScale();
      original.call(pose, x * k, y * k, z * k);
   }
}
*///?}
