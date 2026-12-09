package dev.venti.mixin.world;

import dev.venti.modules.world.BlockBreakingModule;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin({LevelRenderer.class})
public abstract class MixinBlockBreakingLevelRenderer {
   @Inject(method = "destroyBlockProgress", at = @At("HEAD"), cancellable = true)
   private void venti$hideOwnCracks(int breakerId, BlockPos pos, int progress, CallbackInfo ci) {
      if (progress >= 0 && progress < 10 && BlockBreakingModule.hidesCracks()) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && mc.player.getId() == breakerId) {
            ci.cancel();
         }
      }
   }
}
