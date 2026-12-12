package dev.venti.mixin.view;

import dev.venti.modules.view.NametagsModule;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class ViewServerHologramMixin {
   @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
   private void venti$hideNameHologram(Entity entity, Frustum frustum, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
      if (entity instanceof Display.TextDisplay display) {
         try {
            if (NametagsModule.hidesHologram(display)) {
               cir.setReturnValue(false);
            }
         } catch (RuntimeException ignored) {
         }
      }
   }
}
