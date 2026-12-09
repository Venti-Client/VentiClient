package dev.venti.mixin.combatfx;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.venti.modules.combatfx.HitColorModule;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
public abstract class CombatFxHitColorMixin {
   @ModifyReturnValue(method = "getOverlayCoords", at = @At("RETURN"))
   private static int venti$hitColor(int packed, LivingEntityRenderState state, float whiteOverlayProgress) {
      return HitColorModule.overlay(state, packed);
   }
}
