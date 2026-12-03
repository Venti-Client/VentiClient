package dev.venti.mixin.glow;

import com.llamalad7.mixinextras.sugar.Local;
import dev.venti.modules.glow.GlowCapture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks which entity vanilla is submitting, so Player Glow captures only that entity's models. */
@Mixin(EntityRenderDispatcher.class)
public abstract class GlowEntityRenderDispatcherMixin {
   @Inject(method = "submit", at = @At("HEAD"))
   private void venti$glowBegin(CallbackInfo ci, @Local(argsOnly = true) EntityRenderState state) {
      GlowCapture.beginEntity(state);
   }

   @Inject(method = "submit", at = @At("RETURN"))
   private void venti$glowEnd(CallbackInfo ci) {
      GlowCapture.endEntity();
   }
}
