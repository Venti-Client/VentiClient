package dev.venti.mixin.world;

import dev.venti.modules.world.EntityTrailsModule;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Environment(EnvType.CLIENT)
@Mixin({EntityRenderDispatcher.class})
public abstract class MixinEntityTrailsDispatcher {
   @Inject(method = "extractEntity", at = @At("HEAD"))
   private void venti$trailsSeen(Entity entity, float partialTick, CallbackInfoReturnable<?> cir) {
      if (EntityTrailsModule.active) {
         EntityTrailsModule.seen(entity);
      }
   }
}
