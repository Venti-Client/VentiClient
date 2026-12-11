//? if <26.1 {
/*package dev.venti.mixin.player;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.venti.modules.totem.SmallTotemModule;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInHandRenderer.class)
public abstract class PlayerSmallTotemMixin {
   @WrapOperation(
      method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"
      )
   )
   private void venti$smallTotem(
      ItemInHandRenderer renderer,
      LivingEntity entity,
      ItemStack stack,
      ItemDisplayContext context,
      PoseStack pose,
      SubmitNodeCollector collector,
      int light,
      Operation<Void> original
   ) {
      if (!SmallTotemModule.handActive(stack)) {
         original.call(renderer, entity, stack, context, pose, collector, light);
         return;
      }

      pose.pushPose();
      try {
         SmallTotemModule.shapeHand(pose, context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1 : 1);
         original.call(renderer, entity, stack, context, pose, collector, light);
      } finally {
         pose.popPose();
      }
   }
}
*///?}
