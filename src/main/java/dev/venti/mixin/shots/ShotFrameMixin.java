package dev.venti.mixin.shots;

import dev.venti.modules.screenshot.ScreenshotPlusModule;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ShotFrameMixin {
   @Inject(method = "runTick", at = @At("HEAD"))
   private void venti$screenshotFrame(boolean advanceGameTime, CallbackInfo ci) {
      ScreenshotPlusModule.frame();
   }
}
