package dev.venti.mixin.glow;

import dev.venti.modules.glow.GlowCapture;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Player Glow captures models only while the level's entities are submitted (not GUI entity previews). */
@Mixin(LevelRenderer.class)
public abstract class GlowLevelRendererMixin {
   @Inject(method = "submitEntities", at = @At("HEAD"))
   private void venti$glowBegin(CallbackInfo ci) {
      GlowCapture.beginLevel();
   }

   @Inject(method = "submitEntities", at = @At("RETURN"))
   private void venti$glowEnd(CallbackInfo ci) {
      GlowCapture.endLevel();
   }
}
