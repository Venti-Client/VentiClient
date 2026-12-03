package dev.venti.mixin.glow;

import dev.venti.modules.glow.PlayerGlowModule;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Player Glow decides each living entity's outline colour while vanilla extracts its render state. */
@Mixin(LivingEntityRenderer.class)
public abstract class GlowLivingEntityRendererMixin {
   @Inject(
      method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
      at = @At("TAIL")
   )
   private void venti$glowExtract(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
      PlayerGlowModule.extract(entity, state);
   }
}
